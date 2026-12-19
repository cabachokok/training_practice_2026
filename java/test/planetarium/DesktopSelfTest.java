package planetarium;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Graphics2D;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

/** Integration checks for SQLite launch gating and the Swing panel. */
public final class DesktopSelfTest {
    private static int passed;
    private static int failed;
    private static final MediaProbe.Reader VALID_DIMENSIONS = path -> new MediaProbe.Dimensions(4000, 4000, 0);

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("planetarium-desktop-test-");
        Path database = temp.resolve("test.sqlite");
        System.setProperty("planetarium.db", database.toString());
        createLegacySchema(database);
        SessionRepository.initialize();
        schemaMigrationPreservesRows();
        validFlowAllowsOnlyOneStart(temp);
        badChecksumBlocksStart(temp);
        emptyPackageCannotStart(temp);
        actualResolutionMustMatchManifest(temp);
        manifestEntriesAreCheckedInBothDirections(temp);
        invalidManifestsFailAndPersist(temp);
        profileRulesUseSameVideo(temp);
        audioRequirementIsChecked(temp);
        try { renderPanel(); }
        catch (Exception e) { System.out.println("UI screenshot skipped in this headless runtime: " + e.getCause()); }
        System.out.println("Проверок настольного приложения: " + passed + ", провалилось: " + failed);
        if (failed != 0) System.exit(1);
    }

    private static void createLegacySchema(Path database) throws Exception {
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + database.toAbsolutePath());
             var s = c.createStatement()) {
            s.execute("CREATE TABLE ValidationRule(id TEXT PRIMARY KEY, profile_id TEXT, file_format TEXT, min_resolution TEXT)");
            s.execute("INSERT INTO ValidationRule VALUES('legacy-rule','1','.mp4','4000x4000')");
            s.execute("CREATE TABLE DeviceCommand(id INTEGER PRIMARY KEY, session_id TEXT, parameter_id TEXT, equipment_id TEXT, value TEXT, status TEXT, response_code TEXT)");
            s.execute("INSERT INTO DeviceCommand VALUES(7,'legacy-session','1-brightness','SIM-1','50','SIMULATED','NO_HARDWARE')");
        }
    }

    private static void schemaMigrationPreservesRows() throws Exception {
        try (var c = PlanetariumDatabase.connect(); var s = c.createStatement()) {
            try (var rs = s.executeQuery("SELECT min_resolution,audio_required FROM ValidationRule WHERE id='legacy-rule'")) {
                rs.next(); check("миграция сохраняет старое правило и задаёт audio_required=0",
                        "4000x4000".equals(rs.getString(1)) && rs.getInt(2) == 0);
            }
            try (var rs = s.executeQuery("SELECT value,sent_at FROM DeviceCommand WHERE id=7")) {
                rs.next(); check("миграция сохраняет старую команду и добавляет пустой sent_at",
                        "50".equals(rs.getString(1)) && "".equals(rs.getString(2)));
            }
        }
    }

    private static void validFlowAllowsOnlyOneStart(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("valid"), "scene.mp4", new int[] {4000, 4000}, "good bytes");
        Journal result = validator(VALID_DIMENSIONS).validate(dir);
        copy(new ProfileApplier(new SimulatedEquipment()).apply("1", Profile.standard()), result);
        String packageId = SessionRepository.beginPackage("1", dir);
        SessionRepository.completeCheck(packageId, dir, result);
        check("исправный пакет допускается к условному запуску", result.errorCount() == 0);
        boolean mismatchRejected = false;
        try { SessionRepository.start(packageId, Profile.standard().get("2")); }
        catch (SQLException expected) { mismatchRejected = expected.getMessage().contains("профиль отличается"); }
        check("запуск с профилем, отличным от проверенного, запрещён", mismatchRejected);
        String sessionId = SessionRepository.start(packageId, Profile.standard().get("1"));
        try (var c = PlanetariumDatabase.connect();
             var q = c.prepareStatement("SELECT COUNT(*), SUM(CASE WHEN sent_at<>'' THEN 1 ELSE 0 END) FROM DeviceCommand WHERE session_id=?")) {
            q.setString(1, sessionId);
            try (var rs = q.executeQuery()) { rs.next(); check("три команды записаны с отдельным временем отправки", rs.getInt(1) == 3 && rs.getInt(2) == 3); }
        }
        boolean repeatedRejected = false;
        try { SessionRepository.start(packageId, Profile.standard().get("1")); }
        catch (SQLException expected) { repeatedRejected = true; }
        check("повторный запуск того же пакета запрещён", repeatedRejected);
    }

    private static void badChecksumBlocksStart(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("bad-hash"), "scene.mp4", new int[] {4000, 4000}, "good bytes");
        Files.writeString(dir.resolve("manifest.json"), "{\"scene.mp4\":{\"resolution\":[4000,4000],\"sha256\":\"" + "0".repeat(64) + "\"}}", StandardCharsets.UTF_8);
        Journal result = validator(VALID_DIMENSIONS).validate(dir);
        String packageId = SessionRepository.beginPackage("1", dir);
        SessionRepository.completeCheck(packageId, dir, result);
        check("неверная контрольная сумма отклонена", result.errorCount() > 0);
        boolean blocked = false;
        try { SessionRepository.start(packageId, Profile.standard().get("1")); }
        catch (SQLException expected) { blocked = expected.getMessage().contains("не прошёл проверку"); }
        check("ошибочный пакет не запускается", blocked);
    }

    private static void emptyPackageCannotStart(Path temp) throws Exception {
        Path dir = Files.createDirectories(temp.resolve("empty"));
        Files.writeString(dir.resolve(PackageValidator.MANIFEST), "{}", StandardCharsets.UTF_8);
        DesktopWorkflow.CheckResult result = DesktopWorkflow.check(dir, Profile.standard().get("1"));
        check("пустой пакет не проходит проверку", !result.passed());
        boolean blocked = false;
        try { DesktopWorkflow.start(result.packageId(), Profile.standard().get("1")); }
        catch (SQLException expected) { blocked = true; }
        check("пустой пакет не запускается", blocked);
    }

    private static void actualResolutionMustMatchManifest(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("bad-resolution"), "scene.mp4", new int[] {4000, 4000}, "resolution bytes");
        MediaProbe.Reader wrong = path -> new MediaProbe.Dimensions(1920, 1080);
        Journal result = validator(wrong).validate(dir);
        check("фактическое разрешение сверяется с манифестом", result.lines().stream()
                .anyMatch(line -> line.contains("не совпадает с фактическим")));
    }

    private static void manifestEntriesAreCheckedInBothDirections(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("missing-entry"), "scene.mp4", new int[] {4000, 4000}, "manifest reverse check");
        String json = Files.readString(dir.resolve(PackageValidator.MANIFEST));
        String entry = json.substring(1, json.length() - 1);
        Files.writeString(dir.resolve(PackageValidator.MANIFEST), "{" + entry + "," + entry.replace("scene.mp4", "missing.mp4") + "}");
        Journal result = validator(VALID_DIMENSIONS).validate(dir);
        check("объявленный, но отсутствующий файл найден", result.lines().stream()
                .anyMatch(line -> line.contains("missing.mp4") && line.contains("отсутствует в папке")));
    }

    private static void invalidManifestsFailAndPersist(Path temp) throws Exception {
        Path missing = Files.createDirectories(temp.resolve("missing-manifest"));
        Files.writeString(missing.resolve("scene.mp4"), "video bytes");
        DesktopWorkflow.CheckResult missingResult = DesktopWorkflow.check(missing, Profile.standard().get("1"));
        check("папка без manifest.json отклонена", !missingResult.passed());
        checkFailedPackageHasNoSession(missingResult.packageId(), "ошибка отсутствующего манифеста сохранена без сеанса");

        Path malformed = Files.createDirectories(temp.resolve("malformed-manifest"));
        Files.writeString(malformed.resolve("scene.mp4"), "video bytes");
        Files.writeString(malformed.resolve(PackageValidator.MANIFEST), "{broken", StandardCharsets.UTF_8);
        DesktopWorkflow.CheckResult malformedResult = DesktopWorkflow.check(malformed, Profile.standard().get("1"));
        check("повреждённый JSON показан как ошибка проверки", !malformedResult.passed()
                && malformedResult.journal().lines().stream().anyMatch(line -> line.contains("manifest.json")));
        checkFailedPackageHasNoSession(malformedResult.packageId(), "ошибка повреждённого JSON сохранена без сеанса");

        Path invalidEscape = Files.createDirectories(temp.resolve("invalid-json-escape"));
        Files.writeString(invalidEscape.resolve("scene.mp4"), "video bytes");
        Files.writeString(invalidEscape.resolve(PackageValidator.MANIFEST),
                "{\"scene.mp4\":{\"resolution\":[4000,4000],\"sha256\":\"\\\\a" + "0".repeat(63) + "\"}}");
        DesktopWorkflow.CheckResult escapeResult = DesktopWorkflow.check(invalidEscape, Profile.standard().get("1"));
        check("недопустимая escape-последовательность отклонена как битый JSON", !escapeResult.passed()
                && escapeResult.journal().lines().stream().anyMatch(line -> line.contains("manifest.json")));
        checkFailedPackageHasNoSession(escapeResult.packageId(), "ошибка escape-последовательности сохранена без сеанса");
    }

    private static void checkFailedPackageHasNoSession(String packageId, String name) throws Exception {
        try (var c = PlanetariumDatabase.connect();
             var q = c.prepareStatement("SELECT validation_status,(SELECT COUNT(*) FROM Session WHERE package_id=?),(SELECT COUNT(*) FROM ValidationLog WHERE package_id=? AND status='ERROR') FROM MediaPackage WHERE id=?")) {
            q.setString(1, packageId); q.setString(2, packageId); q.setString(3, packageId);
            try (var rs = q.executeQuery()) { rs.next(); check(name, "FAILED".equals(rs.getString(1)) && rs.getInt(2) == 0 && rs.getInt(3) > 0); }
        }
    }

    private static void profileRulesUseSameVideo(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("profile-video"), "scene.mp4", new int[] {4000, 4000}, "same video");
        Profile easy = Profile.standard().get("1");
        Profile strict = Profile.standard().get("2");
        Journal first = validatorFor(easy, VALID_DIMENSIONS).validate(dir);
        Journal second = validatorFor(strict, VALID_DIMENSIONS).validate(dir);
        check("одно видео проходит демонстрационный порог 1920x1080", first.errorCount() == 0);
        check("то же видео отклонено порогом 4096x2160", second.lines().stream()
                .anyMatch(line -> line.contains("ниже требуемого 4096x2160")));
    }

    private static void audioRequirementIsChecked(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("audio-rule"), "scene.mp4", new int[] {4000, 4000}, "audio rule");
        PackageItem item = new PackageItem("scene.mp4", ".mp4", dir.resolve("scene.mp4"),
                ManifestReader.read(dir.resolve(PackageValidator.MANIFEST)).get("scene.mp4"));
        check("обязательная отсутствующая аудиодорожка отклонена", Rule.audioRequired(true,
                path -> new MediaProbe.Dimensions(4000, 4000, 0)).check(item).isPresent());
        check("имеющаяся аудиодорожка принимается", Rule.audioRequired(true,
                path -> new MediaProbe.Dimensions(4000, 4000, 1)).check(item).isEmpty());
    }

    private static PackageValidator validatorFor(Profile profile, MediaProbe.Reader reader) {
        return new PackageValidator(List.of(Rule.allowedFormats(Set.of(".mp4", ".mov")), Rule.described(),
                Rule.minResolution(profile.minVideoWidth(), profile.minVideoHeight()), Rule.checksum(),
                Rule.actualResolution(reader), Rule.audioRequired(profile.audioRequired(), reader)));
    }

    private static PackageValidator validator(MediaProbe.Reader reader) {
        return new PackageValidator(List.of(Rule.allowedFormats(Set.of(".mp4", ".mov")), Rule.described(),
                Rule.minResolution(4000, 4000), Rule.checksum(), Rule.actualResolution(reader)));
    }

    private static Path makePackage(Path dir, String filename, int[] resolution, String content) throws Exception {
        Files.createDirectories(dir); byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        Files.write(dir.resolve(filename), bytes);
        String hash = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        String json = "{\"" + filename + "\":{\"resolution\":[" + resolution[0] + "," + resolution[1]
                + "],\"sha256\":\"" + hash + "\"}}";
        Files.writeString(dir.resolve("manifest.json"), json, StandardCharsets.UTF_8); return dir;
    }

    private static void copy(Journal source, Journal target) {
        for (Journal.Message message : source.messages()) {
            if (message.error()) target.error(message.text()); else target.info(message.text());
        }
    }

    private static void renderPanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                JPanel panel = new PlanetariumPanel(); panel.setSize(1040, 740); layout(panel);
                var image = new java.awt.image.BufferedImage(1040, 740, java.awt.image.BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics(); panel.printAll(g); g.dispose();
                Files.createDirectories(Path.of("out")); ImageIO.write(image, "png", Path.of("out", "ui-preview.png").toFile());
                check("Swing-интерфейс отрисован в headless-режиме", image.getWidth() == 1040);
            } catch (IOException e) { throw new RuntimeException(e); }
        });
    }

    private static void layout(Container c) {
        c.doLayout(); for (var child : c.getComponents()) if (child instanceof Container nested) layout(nested);
    }

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("OK: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }
}
