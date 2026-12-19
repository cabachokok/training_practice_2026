package planetarium;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Atomic persistence operations for one validation run and the simulated launch. */
public final class SessionRepository {
    private SessionRepository() {}

    public static void initialize() throws SQLException, IOException {
        PlanetariumDatabase.initialize();
    }

    public static String beginPackage(String profileId, Path folder) throws SQLException {
        String id = UUID.randomUUID().toString();
        try (Connection c = PlanetariumDatabase.connect(); PreparedStatement p = c.prepareStatement(
                "INSERT INTO MediaPackage(id,profile_id,source_path,validation_status,created_at) VALUES(?,?,?,'CHECKING',?)")) {
            p.setString(1, id); p.setString(2, profileId);
            p.setString(3, folder.toAbsolutePath().normalize().toString()); p.setString(4, Instant.now().toString());
            p.executeUpdate();
        }
        return id;
    }

    public static void completeCheck(String packageId, Path folder, Journal journal) throws SQLException, IOException {
        String checkedAt = Instant.now().toString();
        String status = journal.errorCount() == 0 ? "PASSED" : "FAILED";
        try (Connection c = PlanetariumDatabase.connect()) {
            c.setAutoCommit(false);
            try {
                PackageRecordWriter.replaceFilesAndLog(c, packageId, folder, journal, checkedAt);
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE MediaPackage SET validation_status=?, checked_at=? WHERE id=?")) {
                    p.setString(1, status); p.setString(2, checkedAt); p.setString(3, packageId);
                    if (p.executeUpdate() != 1) throw new SQLException("Запись медиапакета не найдена");
                }
                c.commit();
            } catch (SQLException | IOException e) {
                c.rollback(); throw e;
            }
        }
    }

    /** Succeeds once only, and only after every persisted media file passed validation. */
    public static String start(String packageId, Profile profile) throws SQLException {
        String sessionId = UUID.randomUUID().toString();
        try (Connection c = PlanetariumDatabase.connect()) {
            c.setAutoCommit(false);
            try {
                String status;
                String packageProfileId;
                try (PreparedStatement q = c.prepareStatement("SELECT validation_status,profile_id FROM MediaPackage WHERE id=?")) {
                    q.setString(1, packageId);
                    try (var rs = q.executeQuery()) {
                        if (!rs.next()) throw new SQLException("Пакет проверки не найден");
                        status = rs.getString(1);
                        packageProfileId = rs.getString(2);
                    }
                }
                if (!profile.id().equals(packageProfileId))
                    throw new SQLException("Запуск запрещён: профиль отличается от проверенного пакета");
                if (!"PASSED".equals(status)) throw new SQLException("Запуск запрещён: пакет не прошёл проверку");
                try (PreparedStatement q = c.prepareStatement(
                        "SELECT COUNT(*), SUM(CASE WHEN status='FAILED' THEN 1 ELSE 0 END) FROM MediaFile WHERE package_id=?")) {
                    q.setString(1, packageId);
                    try (var rs = q.executeQuery()) {
                        rs.next();
                        if (rs.getInt(1) == 0 || rs.getInt(2) != 0)
                            throw new SQLException("Запуск запрещён: нет проверенных файлов или есть ошибки");
                    }
                }
                String now = Instant.now().toString();
                try (PreparedStatement p = c.prepareStatement("INSERT INTO Session VALUES(?,?,?,'Оператор',?,'SIMULATED')")) {
                    p.setString(1, sessionId); p.setString(2, packageId); p.setString(3, profile.id()); p.setString(4, now); p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement("""
                        INSERT INTO DeviceCommand(session_id,parameter_id,equipment_id,value,status,response_code,sent_at)
                        VALUES(?,?, 'SIM-1', ?, 'SIMULATED', 'NO_HARDWARE', ?)""")) {
                    for (String key : List.of("brightness", "volume", "scene_order")) {
                        p.setString(1, sessionId); p.setString(2, profile.id() + "-" + key);
                        p.setString(3, profile.parameter(key)); p.setString(4, Instant.now().toString()); p.addBatch();
                    }
                    p.executeBatch();
                }
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE MediaPackage SET validation_status='STARTED' WHERE id=? AND validation_status='PASSED'")) {
                    p.setString(1, packageId);
                    if (p.executeUpdate() != 1) throw new SQLException("Пакет уже запущен или изменился");
                }
                c.commit();
                return sessionId;
            } catch (SQLException e) {
                c.rollback(); throw e;
            }
        }
    }
}
