package planetarium;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** SQLite schema matching the project's logical data model. */
public final class PlanetariumDatabase {
    public static final Path DB_PATH = databasePath();

    private static Path databasePath() {
        String configured = System.getProperty("planetarium.db");
        if (configured != null && !configured.isBlank()) return Path.of(configured);
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            if (local != null && !local.isBlank()) return Path.of(local, "Planetarium", "data", "planetarium.sqlite");
        }
        return Path.of(System.getProperty("user.home"), ".planetarium", "planetarium.sqlite");
    }

    private PlanetariumDatabase() {}

    public static Connection connect() throws SQLException {
        Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB_PATH.toAbsolutePath());
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys = ON");
            s.execute("PRAGMA busy_timeout = 10000");
        }
        return c;
    }

    public static void initialize() throws SQLException, IOException {
        Files.createDirectories(DB_PATH.getParent());
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS DomeProfile(
                    id TEXT PRIMARY KEY, name TEXT NOT NULL, dome_resolution TEXT NOT NULL,
                    brightness INTEGER NOT NULL CHECK(brightness BETWEEN 0 AND 100),
                    volume INTEGER NOT NULL CHECK(volume BETWEEN 0 AND 90), scene_order TEXT NOT NULL)""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS Equipment(
                    id TEXT PRIMARY KEY, type TEXT NOT NULL, address TEXT NOT NULL, link_status TEXT NOT NULL)""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS ValidationRule(
                    id TEXT PRIMARY KEY, profile_id TEXT NOT NULL REFERENCES DomeProfile(id),
                    file_format TEXT NOT NULL, min_resolution TEXT NOT NULL,
                    audio_required INTEGER NOT NULL DEFAULT 0 CHECK(audio_required IN (0,1)))""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS ProfileParameter(
                    id TEXT PRIMARY KEY, profile_id TEXT NOT NULL REFERENCES DomeProfile(id),
                    equipment_id TEXT NOT NULL REFERENCES Equipment(id), name TEXT NOT NULL, value TEXT NOT NULL)""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS MediaPackage(
                    id TEXT PRIMARY KEY, profile_id TEXT NOT NULL REFERENCES DomeProfile(id),
                    source_path TEXT NOT NULL, validation_status TEXT NOT NULL,
                    created_at TEXT NOT NULL, checked_at TEXT)""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS MediaFile(
                    id INTEGER PRIMARY KEY, package_id TEXT NOT NULL REFERENCES MediaPackage(id) ON DELETE CASCADE,
                    name TEXT NOT NULL, file_format TEXT NOT NULL, declared_resolution TEXT,
                    sha256 TEXT NOT NULL, status TEXT NOT NULL, error_text TEXT NOT NULL DEFAULT '',
                    UNIQUE(package_id, name))""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS ValidationLog(
                    id INTEGER PRIMARY KEY, package_id TEXT NOT NULL REFERENCES MediaPackage(id) ON DELETE CASCADE,
                    checked_at TEXT NOT NULL, status TEXT NOT NULL, message TEXT NOT NULL)""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS Session(
                    id TEXT PRIMARY KEY, package_id TEXT NOT NULL UNIQUE REFERENCES MediaPackage(id),
                    profile_id TEXT NOT NULL REFERENCES DomeProfile(id), operator TEXT NOT NULL,
                    started_at TEXT NOT NULL, status TEXT NOT NULL)""");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS DeviceCommand(
                    id INTEGER PRIMARY KEY, session_id TEXT NOT NULL REFERENCES Session(id) ON DELETE CASCADE,
                    parameter_id TEXT NOT NULL REFERENCES ProfileParameter(id), equipment_id TEXT NOT NULL REFERENCES Equipment(id),
                    value TEXT NOT NULL, status TEXT NOT NULL, response_code TEXT NOT NULL, sent_at TEXT NOT NULL)""");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_media_package_status ON MediaPackage(validation_status)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_validation_log_package ON ValidationLog(package_id, checked_at)");
        }
        ensureValidationRuleAudioColumn();
        ensureDeviceCommandSentAtColumn();
        seedProfiles();
    }

    private static void ensureDeviceCommandSentAtColumn() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            boolean present = false;
            try (var columns = s.executeQuery("PRAGMA table_info(DeviceCommand)")) {
                while (columns.next()) if ("sent_at".equals(columns.getString("name"))) present = true;
            }
            if (!present) s.execute("ALTER TABLE DeviceCommand ADD COLUMN sent_at TEXT NOT NULL DEFAULT ''");
        }
    }

    private static void ensureValidationRuleAudioColumn() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            boolean present = false;
            try (var columns = s.executeQuery("PRAGMA table_info(ValidationRule)")) {
                while (columns.next()) if ("audio_required".equals(columns.getString("name"))) present = true;
            }
            if (!present) s.execute("ALTER TABLE ValidationRule ADD COLUMN audio_required INTEGER NOT NULL DEFAULT 0 CHECK(audio_required IN (0,1))");
        }
    }

    private static void seedProfiles() throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement p = c.prepareStatement("INSERT INTO DomeProfile VALUES(?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET dome_resolution=excluded.dome_resolution")) {
                for (Profile profile : Profile.standard().values()) {
                    p.setString(1, profile.id()); p.setString(2, profile.name());
                    p.setString(3, profile.minVideoWidth() + "x" + profile.minVideoHeight());
                    p.setInt(4, profile.brightness()); p.setInt(5, profile.volume()); p.setString(6, profile.sceneOrder()); p.addBatch();
                }
                p.executeBatch();
            }
            try (PreparedStatement p = c.prepareStatement("INSERT OR IGNORE INTO Equipment VALUES(?,?,?,?)")) {
                p.setString(1, "SIM-1"); p.setString(2, "SimulatedEquipment"); p.setString(3, "local simulator"); p.setString(4, "SIMULATED"); p.executeUpdate();
            }
            try (PreparedStatement rule = c.prepareStatement("INSERT INTO ValidationRule(id,profile_id,file_format,min_resolution,audio_required) VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET min_resolution=excluded.min_resolution,audio_required=excluded.audio_required");
                 PreparedStatement param = c.prepareStatement("INSERT OR IGNORE INTO ProfileParameter VALUES(?,?,?,?,?)")) {
                for (Profile profile : Profile.standard().values()) {
                    for (String format : List.of(".mp4", ".mov")) {
                        rule.setString(1, profile.id() + format); rule.setString(2, profile.id());
                        rule.setString(3, format); rule.setString(4, profile.minVideoWidth() + "x" + profile.minVideoHeight());
                        rule.setInt(5, profile.audioRequired() ? 1 : 0); rule.addBatch();
                    }
                    for (String key : List.of("brightness", "volume", "scene_order")) {
                        param.setString(1, profile.id() + "-" + key); param.setString(2, profile.id());
                        param.setString(3, "SIM-1"); param.setString(4, key); param.setString(5, profile.parameter(key)); param.addBatch();
                    }
                }
                rule.executeBatch(); param.executeBatch();
            }
            c.commit();
        }
    }
}
