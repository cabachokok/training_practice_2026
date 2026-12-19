package planetarium;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Проверяет состав пакета в обе стороны и прогоняет правила по каждому файлу. */
public final class PackageValidator {
    public static final String MANIFEST = "manifest.json";
    private final List<Rule> rules;

    public PackageValidator(List<Rule> rules) { this.rules = List.copyOf(rules); }

    public Journal validate(Path dir) throws IOException {
        Journal journal = new Journal();
        journal.info("Проверка пакета: " + dir);
        List<String> problems = new ArrayList<>();
        int checked = 0;
        Path manifestPath = dir.resolve(MANIFEST);
        Map<String, ManifestReader.Entry> manifest = Map.of();
        boolean manifestUsable = false;
        if (!Files.isDirectory(dir)) {
            problems.add("[ОШИБКА] Папка с пакетом не найдена");
        } else if (!Files.isRegularFile(manifestPath)) {
            problems.add("[ОШИБКА] В пакете нет файла " + MANIFEST);
        } else {
            try {
                manifest = ManifestReader.read(manifestPath);
                manifestUsable = true;
            } catch (IOException | RuntimeException e) {
                problems.add("[ОШИБКА] manifest.json: " + safeMessage(e));
            }
        }
        if (Files.isDirectory(dir)) {
            if (manifestUsable) {
                for (String name : manifest.keySet()) {
                    if (!Files.isRegularFile(dir.resolve(name))) {
                        problems.add("[ОШИБКА] Файл " + name + ": указан в manifest.json, но отсутствует в папке");
                    }
                }
            }
            List<Path> files;
            try (Stream<Path> stream = Files.list(dir)) {
                files = stream.filter(Files::isRegularFile).sorted().toList();
            }
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.equals(MANIFEST)) continue;
                checked++;
                PackageItem item = new PackageItem(name, PackageItem.extensionOf(name), file, manifest.get(name));
                journal.addFile(item);
                if (!manifestUsable) {
                    problems.add("[ОШИБКА] Файл " + name + ": проверка невозможна без корректного manifest.json");
                    continue;
                }
                List<String> fileErrors = new ArrayList<>();
                for (Rule rule : rules) rule.check(item).ifPresent(fileErrors::add);
                if (fileErrors.isEmpty()) journal.info("[OK] Файл " + name + ": прошёл проверку");
                for (String error : fileErrors) problems.add("[ОШИБКА] Файл " + name + ": " + error);
            }
        }
        if (problems.isEmpty()) {
            journal.info("СТАТУС: УСПЕШНО. Проверено файлов: " + checked + ", все валидны.");
        } else {
            journal.info("СТАТУС: ОШИБКА. Проверено файлов: " + checked + ". Найдено проблем: " + problems.size());
        }
        problems.forEach(journal::error);
        return journal;
    }

    private static String safeMessage(Exception error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
}
