package planetarium;

import java.util.Optional;
import java.util.Set;

/**
 * Правило проверки файла пакета. Один тип проверки — один объект этого интерфейса.
 * Новый тип проверки добавляется новой реализацией; класс PackageValidator не меняется.
 */
@FunctionalInterface
public interface Rule {

    /** Текст ошибки или пустой Optional, если файл правило прошёл. */
    Optional<String> check(PackageItem item);

    static Rule allowedFormats(Set<String> extensions) {
        return item -> extensions.contains(item.extension())
                ? Optional.empty()
                : Optional.of("недопустимый формат " + item.extension());
    }

    static Rule described() {
        return item -> item.entry() == null
                ? Optional.of("файл не описан в manifest.json")
                : Optional.empty();
    }

    static Rule minResolution(int minWidth, int minHeight) {
        return item -> {
            if (item.entry() == null) {
                return Optional.empty();
            }
            int w = item.entry().width();
            int h = item.entry().height();
            return (w < minWidth || h < minHeight)
                    ? Optional.of("разрешение " + w + "x" + h + " ниже требуемого " + minWidth + "x" + minHeight)
                    : Optional.empty();
        };
    }

    static Rule checksum() {
        return item -> {
            if (item.entry() == null) {
                return Optional.empty();
            }
            return item.sha256().equalsIgnoreCase(item.entry().sha256())
                    ? Optional.empty()
                    : Optional.of("контрольная сумма не совпадает (файл повреждён)");
        };
    }

    /** Сверяет разрешение из манифеста с первым реальным видеопотоком. */
    static Rule actualResolution() {
        return actualResolution(MediaProbe::read);
    }

    static Rule actualResolution(MediaProbe.Reader probe) {
        return item -> {
            if (item.entry() == null || !(item.extension().equals(".mp4") || item.extension().equals(".mov"))) {
                return Optional.empty();
            }
            try {
                MediaProbe.Dimensions actual = probe.read(item.path());
                if (actual.width() != item.entry().width() || actual.height() != item.entry().height()) {
                    return Optional.of("разрешение в manifest.json " + item.entry().width() + "x" + item.entry().height()
                            + " не совпадает с фактическим " + actual.width() + "x" + actual.height());
                }
                return Optional.empty();
            } catch (java.io.IOException e) {
                return Optional.of("не удалось проверить видеопоток: " + e.getMessage());
            }
        };
    }
}
