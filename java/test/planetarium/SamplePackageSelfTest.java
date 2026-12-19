package planetarium;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/** Runs committed sample folders through the real ffprobe-backed desktop workflow. */
public final class SamplePackageSelfTest {
    private static int passed;
    private static int failed;

    private SamplePackageSelfTest() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 5) throw new IllegalArgumentException(
                "Ожидаются пути к valid_package, invalid_checksum, missing_manifest, malformed_manifest и missing_manifest_entry");
        Path db = Files.createTempDirectory("planetarium-sample-test-").resolve("sample.sqlite");
        System.setProperty("planetarium.db", db.toString());
        SessionRepository.initialize();
        Profile profile = Profile.standard().get("1");

        DesktopWorkflow.CheckResult valid = DesktopWorkflow.check(Path.of(args[0]), profile);
        check("исправный демонстрационный пакет проходит проверку", valid.passed());
        if (valid.passed()) {
            SessionRepository.start(valid.packageId(), profile);
            check("условный запуск исправного пакета записан", true);
        } else check("условный запуск исправного пакета записан", false);

        DesktopWorkflow.CheckResult strict = DesktopWorkflow.check(Path.of(args[0]), Profile.standard().get("2"));
        check("то же видео отклонено более строгим профилем", !strict.passed()
                && strict.journal().lines().stream().anyMatch(line -> line.contains("ниже требуемого 4096x2160")));
        check("отсутствующая обязательная аудиодорожка отмечена", strict.journal().lines().stream()
                .anyMatch(line -> line.contains("отсутствует обязательная аудиодорожка")));

        DesktopWorkflow.CheckResult invalid = DesktopWorkflow.check(Path.of(args[1]), profile);
        check("пакет с неверной контрольной суммой отклонён", !invalid.passed());
        check("ошибка суммы показана в журнале", invalid.journal().lines().stream()
                .anyMatch(line -> line.contains("контрольная сумма не совпадает")));

        DesktopWorkflow.CheckResult missing = DesktopWorkflow.check(Path.of(args[2]), profile);
        check("реальная тестовая папка без manifest.json отклонена", !missing.passed());
        checkFailureState(missing.packageId(), "ошибка отсутствующего манифеста сохранена как ERROR без Session");

        DesktopWorkflow.CheckResult malformed = DesktopWorkflow.check(Path.of(args[3]), profile);
        check("реальный повреждённый JSON отклонён", !malformed.passed()
                && malformed.journal().lines().stream().anyMatch(line -> line.contains("manifest.json")));
        checkFailureState(malformed.packageId(), "ошибка повреждённого JSON сохранена как ERROR без Session");

        DesktopWorkflow.CheckResult reverse = DesktopWorkflow.check(Path.of(args[4]), profile);
        check("реальная запись манифеста о пропавшем файле найдена", !reverse.passed()
                && reverse.journal().lines().stream().anyMatch(line -> line.contains("missing_scene.mp4")
                && line.contains("отсутствует в папке")));
        checkFailureState(reverse.packageId(), "обратная ошибка манифеста сохранена как ERROR без Session");

        System.out.println("Проверок демонстрационных пакетов: " + passed + ", провалилось: " + failed);
        if (failed != 0) System.exit(1);
    }

    private static void checkFailureState(String packageId, String name) throws Exception {
        try (var c = PlanetariumDatabase.connect();
             PreparedStatement q = c.prepareStatement("SELECT validation_status,(SELECT COUNT(*) FROM Session WHERE package_id=?),(SELECT COUNT(*) FROM ValidationLog WHERE package_id=? AND status='ERROR') FROM MediaPackage WHERE id=?")) {
            q.setString(1, packageId); q.setString(2, packageId); q.setString(3, packageId);
            try (ResultSet rs = q.executeQuery()) {
                rs.next(); check(name, "FAILED".equals(rs.getString(1)) && rs.getInt(2) == 0 && rs.getInt(3) > 0);
            }
        }
    }

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("OK: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }
}
