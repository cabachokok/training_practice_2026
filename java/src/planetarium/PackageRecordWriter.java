package planetarium;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/** Writes per-file outcomes and validation messages inside the caller's transaction. */
final class PackageRecordWriter {
    private PackageRecordWriter() {}

    static void replaceFilesAndLog(Connection c, String packageId, Path folder,
                                   Journal journal, String checkedAt) throws SQLException, IOException {
        Map<String, PackageItem> checkedFiles = new HashMap<>();
        for (PackageItem item : journal.files()) checkedFiles.put(item.name(), item);
        Map<String, String> problems = fileProblems(journal);
        try (PreparedStatement clear = c.prepareStatement("DELETE FROM MediaFile WHERE package_id=?")) {
            clear.setString(1, packageId); clear.executeUpdate();
        }
        try (PreparedStatement clear = c.prepareStatement("DELETE FROM ValidationLog WHERE package_id=?")) {
            clear.setString(1, packageId); clear.executeUpdate();
        }
        try (PreparedStatement insert = c.prepareStatement("""
                INSERT INTO MediaFile(package_id,name,file_format,declared_resolution,sha256,status,error_text)
                VALUES(?,?,?,?,?,?,?)""")) {
            if (Files.isDirectory(folder)) {
                try (var stream = Files.list(folder)) {
                    for (Path path : stream.filter(Files::isRegularFile).sorted().toList()) {
                        String name = path.getFileName().toString();
                        if (name.equals(PackageValidator.MANIFEST)) continue;
                        PackageItem item = checkedFiles.get(name);
                        ManifestReader.Entry entry = item == null ? null : item.entry();
                        String resolution = entry == null ? null : entry.width() + "x" + entry.height();
                        String sha = "";
                        if (item != null && entry != null) {
                            try { sha = item.sha256(); }
                            catch (RuntimeException e) { problems.putIfAbsent(name, "не удалось получить SHA-256"); }
                        }
                        String error = problems.getOrDefault(name, item == null ? "файл не был включён в проверку" : "");
                        insert.setString(1, packageId); insert.setString(2, name);
                        insert.setString(3, PackageItem.extensionOf(name)); insert.setString(4, resolution);
                        insert.setString(5, sha); insert.setString(6, error.isEmpty() ? "PASSED" : "FAILED");
                        insert.setString(7, error); insert.addBatch();
                    }
                }
            }
            insert.executeBatch();
        }
        try (PreparedStatement insert = c.prepareStatement(
                "INSERT INTO ValidationLog(package_id,checked_at,status,message) VALUES(?,?,?,?)")) {
            for (String line : journal.lines()) {
                insert.setString(1, packageId); insert.setString(2, checkedAt);
                insert.setString(3, line.startsWith("[ОШИБКА]") || line.contains("СТАТУС: ОШИБКА") ? "ERROR" : "INFO");
                insert.setString(4, line); insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static Map<String, String> fileProblems(Journal journal) {
        Map<String, String> result = new HashMap<>();
        for (String line : journal.lines()) {
            if (!line.startsWith("[ОШИБКА] Файл ")) continue;
            int colon = line.indexOf(": ", 14);
            if (colon > 14) result.merge(line.substring(14, colon), line.substring(colon + 2), (a, b) -> a + "; " + b);
        }
        return result;
    }
}
