package planetarium;

import java.nio.file.Files;
import java.nio.file.Path;

/** Runs the sample media folders through the real ffprobe-backed desktop workflow. */
public final class SamplePackageSelfTest {
    private static int passed;
    private static int failed;

    private SamplePackageSelfTest() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Ожидаются пути к исправному и ошибочному пакетам");
        Path db = Files.createTempDirectory("planetarium-sample-test-").resolve("sample.sqlite");
        System.setProperty("planetarium.db", db.toString());
        SessionRepository.initialize();
        Profile profile = Profile.standard().get("1");

        DesktopWorkflow.CheckResult valid = DesktopWorkflow.check(Path.of(args[0]), profile);
        check("исправный демонстрационный пакет проходит проверку", valid.passed());
        if (valid.passed()) {
            SessionRepository.start(valid.packageId(), profile);
            check("условный запуск исправного пакета записан", true);
        } else {
            check("условный запуск исправного пакета записан", false);
        }

        DesktopWorkflow.CheckResult invalid = DesktopWorkflow.check(Path.of(args[1]), profile);
        check("пакет с неверной контрольной суммой отклонён", !invalid.passed());
        check("ошибка суммы показана в журнале", invalid.journal().lines().stream()
                .anyMatch(line -> line.contains("контрольная сумма не совпадает")));
        System.out.println("Проверок демонстрационных пакетов: " + passed + ", провалилось: " + failed);
        if (failed != 0) System.exit(1);
    }

    private static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("OK: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }
}
