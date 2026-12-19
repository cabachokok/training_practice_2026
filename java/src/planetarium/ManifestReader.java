package planetarium;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Читает manifest.json пакета: имя файла -> разрешение и эталонный SHA-256. */
public final class ManifestReader {

    /** Запись манифеста: разрешение и SHA-256, записанный при создании пакета. */
    public record Entry(int width, int height, String sha256) {}

    private ManifestReader() {}

    public static Map<String, Entry> read(Path file) throws IOException {
        Object root = new JsonParser(Files.readString(file, StandardCharsets.UTF_8)).parseDocument();
        Map<String, Entry> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> item : asMap(root).entrySet()) {
            String name = item.getKey();
            if (name.isBlank() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\\\")) {
                throw new IllegalArgumentException("manifest.json: недопустимое имя файла " + name);
            }
            Map<String, Object> info = asMap(item.getValue());
            List<Object> res = asList(info.get("resolution"));
            if (res.size() != 2 || !(res.get(0) instanceof Long width) || !(res.get(1) instanceof Long height)
                    || width < 1 || height < 1 || !(info.get("sha256") instanceof String sha)
                    || !sha.matches("(?i)[0-9a-f]{64}")) {
                throw new IllegalArgumentException("manifest.json: неверные resolution или sha256 для " + name);
            }
            result.put(name, new Entry(Math.toIntExact(width), Math.toIntExact(height), sha));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        if (o instanceof Map<?, ?> m) {
            return (Map<String, Object>) m;
        }
        throw new IllegalArgumentException("manifest.json: ожидался объект");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object o) {
        if (o instanceof List<?> l) {
            return (List<Object>) l;
        }
        throw new IllegalArgumentException("manifest.json: ожидался массив");
    }

    /** Минимальный разбор JSON: объекты, массивы, строки и целые числа. Этого хватает для manifest.json. */
    private static final class JsonParser {
        private final String s;
        private int pos;

        JsonParser(String s) {
            this.s = s;
        }

        Object parseDocument() {
            Object value = parseValue();
            skipWs();
            if (pos != s.length()) throw error("лишние данные после JSON");
            return value;
        }

        Object parseValue() {
            skipWs();
            char c = peek();
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> m = new LinkedHashMap<>();
            expect('{');
            skipWs();
            if (peek() == '}') {
                pos++;
                return m;
            }
            while (true) {
                skipWs();
                String key = parseString();
                skipWs();
                expect(':');
                if (m.containsKey(key)) throw error("повторяющийся ключ " + key);
                m.put(key, parseValue());
                skipWs();
                char c = next();
                if (c == '}') {
                    return m;
                }
                if (c != ',') {
                    throw error("ожидалась запятая или '}'");
                }
            }
        }

        private List<Object> parseArray() {
            List<Object> a = new ArrayList<>();
            expect('[');
            skipWs();
            if (peek() == ']') {
                pos++;
                return a;
            }
            while (true) {
                a.add(parseValue());
                skipWs();
                char c = next();
                if (c == ']') {
                    return a;
                }
                if (c != ',') {
                    throw error("ожидалась запятая или ']'");
                }
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') return sb.toString();
                if (c < 0x20) throw error("управляющий символ в строке");
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                char escape = next();
                switch (escape) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (pos + 4 > s.length()) throw error("обрезанная escape-последовательность");
                        try { sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16)); }
                        catch (NumberFormatException e) { throw error("неверная Unicode escape-последовательность"); }
                        pos += 4;
                    }
                    default -> throw error("недопустимая escape-последовательность");
                }
            }
        }

        private Long parseNumber() {
            int start = pos;
            if (pos < s.length() && s.charAt(pos) == '-') pos++;
            if (pos >= s.length() || s.charAt(pos) < '0' || s.charAt(pos) > '9')
                throw error("ожидалось целое число");
            if (s.charAt(pos) == '0') {
                pos++;
                if (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9')
                    throw error("ноль не может иметь ведущие цифры");
            } else {
                while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') pos++;
            }
            return Long.parseLong(s.substring(start, pos));
        }

        private char peek() {
            if (pos >= s.length()) {
                throw error("неожиданный конец текста");
            }
            return s.charAt(pos);
        }

        private char next() {
            char c = peek();
            pos++;
            return c;
        }

        private void expect(char ch) {
            if (next() != ch) {
                throw error("ожидался символ '" + ch + "'");
            }
        }

        private void skipWs() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        private IllegalArgumentException error(String msg) {
            return new IllegalArgumentException("manifest.json, позиция " + pos + ": " + msg);
        }
    }
}
