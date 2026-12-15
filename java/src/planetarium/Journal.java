package planetarium;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ordered validation messages, error count and files checked by the validator. */
public final class Journal {
    private final List<String> lines = new ArrayList<>();
    private final Map<String, PackageItem> files = new LinkedHashMap<>();
    private int errors;

    public void info(String text) { lines.add(text); }
    public void error(String text) { lines.add(text); errors++; }
    public int errorCount() { return errors; }
    public List<String> lines() { return List.copyOf(lines); }

    void addFile(PackageItem item) { files.put(item.name(), item); }
    List<PackageItem> files() { return List.copyOf(files.values()); }
}
