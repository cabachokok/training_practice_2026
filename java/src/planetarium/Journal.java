package planetarium;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ordered validation messages, error count and files checked by the validator. */
public final class Journal {
    public record Message(String text, boolean error) {}

    private final List<Message> messages = new ArrayList<>();
    private final Map<String, PackageItem> files = new LinkedHashMap<>();
    private int errors;

    public void info(String text) { messages.add(new Message(text, false)); }
    public void error(String text) { messages.add(new Message(text, true)); errors++; }
    public int errorCount() { return errors; }
    public List<String> lines() { return messages.stream().map(Message::text).toList(); }
    public List<Message> messages() { return List.copyOf(messages); }

    void addFile(PackageItem item) { files.put(item.name(), item); }
    List<PackageItem> files() { return List.copyOf(files.values()); }
}
