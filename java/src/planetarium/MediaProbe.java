package planetarium;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads actual video-stream dimensions using FFprobe, without invoking a shell. */
public final class MediaProbe {
    private static final Pattern DIMENSIONS = Pattern.compile("^(\\d+)x(\\d+)$");
    private MediaProbe() {}

    public record Dimensions(int width, int height) {}

    @FunctionalInterface
    public interface Reader {
        Dimensions read(Path video) throws IOException;
    }

    public static Dimensions read(Path video) throws IOException {
        Path executable = findFfprobe();
        Process process;
        try {
            process = new ProcessBuilder(
                    executable.toString(), "-v", "error", "-select_streams", "v:0",
                    "-show_entries", "stream=width,height", "-of", "csv=p=0:s=x",
                    video.toAbsolutePath().toString())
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
            Matcher m = DIMENSIONS.matcher(output.lines().findFirst().orElse(""));
            if (!m.matches()) throw new IOException("Видеопоток с корректным разрешением не найден");
            return new Dimensions(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Проверка видео прервана", e);
        } catch (NumberFormatException e) {
            throw new IOException("Некорректные размеры видеопотока", e);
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

        String executable = System.getProperty("os.name", "").toLowerCase().contains("win")
                ? "ffprobe.exe" : "ffprobe";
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
        return Path.of(executable); // Development fallback: resolve through PATH.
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
