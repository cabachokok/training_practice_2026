package planetarium;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Reads video dimensions and audio-stream presence using FFprobe. */
public final class MediaProbe {
    private MediaProbe() {}

    public record Dimensions(int width, int height, int audioStreams) {
        public Dimensions(int width, int height) { this(width, height, 0); }
        public boolean hasAudio() { return audioStreams > 0; }
    }

    @FunctionalInterface
    public interface Reader {
        Dimensions read(Path video) throws IOException;
    }

    public static Dimensions read(Path video) throws IOException {
        Path executable = findFfprobe();
        Process process;
        try {
            process = new ProcessBuilder(executable.toString(), "-v", "error",
                    "-show_entries", "stream=codec_type,width,height",
                    "-of", "compact=p=0:nk=0", video.toAbsolutePath().toString())
                    .redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("Не удалось запустить ffprobe: " + executable, e);
        }
        try {
            if (!process.waitFor(Duration.ofSeconds(20).toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new IOException("ffprobe не завершился за 20 секунд");
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (process.exitValue() != 0) {
                String detail = output.lines().findFirst().orElse("неизвестная ошибка");
                throw new IOException("Файл не читается как видео: " + detail.substring(0, Math.min(180, detail.length())));
            }
            int width = -1, height = -1, audio = 0;
            for (String line : output.lines().toList()) {
                Map<String, String> fields = new LinkedHashMap<>();
                for (String part : line.split("\\|")) {
                    int equals = part.indexOf('=');
                    if (equals > 0) fields.put(part.substring(0, equals), part.substring(equals + 1));
                }
                if ("audio".equals(fields.get("codec_type"))) audio++;
                if ("video".equals(fields.get("codec_type")) && width < 0) {
                    try {
                        width = Integer.parseInt(fields.get("width"));
                        height = Integer.parseInt(fields.get("height"));
                    } catch (NumberFormatException | NullPointerException e) {
                        throw new IOException("Видеопоток без корректного разрешения", e);
                    }
                }
            }
            if (width < 0 || height < 0) throw new IOException("Видеопоток с корректным разрешением не найден");
            return new Dimensions(width, height, audio);
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Проверка видео прервана", e);
        }
    }

    private static Path findFfprobe() throws IOException {
        String configured = System.getProperty("planetarium.ffprobe");
        if (configured != null && !configured.isBlank()) {
            Path path = Path.of(configured);
            if (!java.nio.file.Files.isRegularFile(path))
                throw new IOException("Файл из свойства planetarium.ffprobe не найден: " + path);
            return path;
        }
        String executable = System.getProperty("os.name", "").toLowerCase().contains("win") ? "ffprobe.exe" : "ffprobe";
        Path appDir = applicationDirectory();
        if (appDir != null) {
            Path bundled = appDir.resolve(executable);
            if (java.nio.file.Files.isRegularFile(bundled)) return bundled;
        }
        Path root = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        for (int depth = 0; depth < 4 && root != null; depth++, root = root.getParent()) {
            Path bundled = root.resolve("tools").resolve("ffmpeg").resolve("bin").resolve(executable);
            if (java.nio.file.Files.isRegularFile(bundled)) return bundled;
        }
        return Path.of(executable);
    }

    private static Path applicationDirectory() {
        try {
            Path location = Path.of(MediaProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return java.nio.file.Files.isDirectory(location) ? location : location.getParent();
        } catch (Exception ignored) {
            return null;
        }
    }
}
