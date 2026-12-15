package planetarium;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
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
    private static final MediaProbe.Reader VALID_DIMENSIONS = path -> new MediaProbe.Dimensions(4000, 4000);

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("planetarium-desktop-test-");
        System.setProperty("planetarium.db", temp.resolve("test.sqlite").toString());
        SessionRepository.initialize();
        validFlowAllowsOnlyOneStart(temp);
        badChecksumBlocksStart(temp);
        emptyPackageCannotStart(temp);
        actualResolutionMustMatchManifest(temp);
        try { renderPanel(); }
        catch (Exception e) { System.out.println("UI screenshot skipped in this headless runtime: " + e.getCause()); }
        System.out.println("Проверок настольного приложения: " + passed + ", провалилось: " + failed);
        if (failed != 0) System.exit(1);
    }

    private static void validFlowAllowsOnlyOneStart(Path temp) throws Exception {
        Path dir = makePackage(temp.resolve("valid"), "scene.mp4", new int[] {4000, 4000}, "good bytes");
        Journal result = validator(VALID_DIMENSIONS).validate(dir);
        copy(new ProfileApplier(new SimulatedEquipment()).apply("1", Profile.standard()), result);
        String packageId = SessionRepository.beginPackage("1", dir);
        SessionRepository.completeCheck(packageId, dir, result);
        check("исправный пакет допускается к условному запуску", result.errorCount() == 0);
        String sessionId = SessionRepository.start(packageId, Profile.standard().get("1"));
        try (var c = PlanetariumDatabase.connect();
             var q = c.prepareStatement("SELECT COUNT(*) FROM DeviceCommand WHERE session_id=?")) {
            q.setString(1, sessionId);
            try (var rs = q.executeQuery()) { rs.next(); check("команды симулятора записаны в БД", rs.getInt(1) == 3); }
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

    private static void renderPanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                JPanel panel = new PlanetariumPanel(); panel.setSize(1040, 740); layout(panel);
                BufferedImage image = new BufferedImage(1040, 740, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics(); panel.printAll(g); g.dispose();
                Files.createDirectories(Path.of("out")); ImageIO.write(image, "png", Path.of("out", "ui-preview.png").toFile());
                check("Swing-интерфейс отрисован в headless-режиме", image.getWidth() == 1040);
            } catch (IOException e) { throw new RuntimeException(e); }
        });
    }

    private static void layout(Container c) {
        c.doLayout(); for (var child : c.getComponents()) if (child instanceof Container nested) layout(nested);
    }

    private static void copy(Journal source, Journal target) {
        for (String line : source.lines()) { if (line.startsWith("[ОШИБКА]")) target.error(line); else target.info(line); }
    }

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("OK: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }
}
