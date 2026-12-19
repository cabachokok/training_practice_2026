package planetarium;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;

/** Coordinates validation, profile simulation and persistence in SQLite. */
public final class DesktopWorkflow {
    private DesktopWorkflow() {}

    public record CheckResult(String packageId, Journal journal, boolean passed) {}

    public static CheckResult check(Path folder, Profile profile) throws Exception {
        String id = SessionRepository.beginPackage(profile.id(), folder);
        Journal result = new Journal();
        try {
            Journal validation = new PackageValidator(List.of(
                    Rule.allowedFormats(Set.of(".mp4", ".mov")), Rule.described(),
                    Rule.minResolution(profile.minVideoWidth(), profile.minVideoHeight()), Rule.checksum(),
                    Rule.actualResolution(), Rule.audioRequired(profile.audioRequired()))).validate(folder);
            copy(validation, result);
            if (validation.errorCount() == 0 && validation.files().isEmpty()) {
                result.error("[ОШИБКА] Медиапакет не содержит видеофайлов");
            }
            if (validation.errorCount() == 0 && !validation.files().isEmpty()) {
                copy(new ProfileApplier(new SimulatedEquipment()).apply(profile.id(), Map.of(profile.id(), profile)), result);
            }
        } catch (Exception e) {
            result.error("[ОШИБКА] Не удалось завершить проверку: " + rootMessage(e));
        }
        SessionRepository.completeCheck(id, folder, result);
        return new CheckResult(id, result, result.errorCount() == 0);
    }

    public static String start(String packageId, Profile profile) throws Exception {
        return SessionRepository.start(packageId, profile);
    }

    static String rootMessage(Throwable error) {
        Throwable t = error;
        while (t.getCause() != null) t = t.getCause();
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    private static void copy(Journal source, Journal target) {
        source.files().forEach(target::addFile);
        for (Journal.Message message : source.messages()) {
            if (message.error()) target.error(message.text()); else target.info(message.text());
        }
    }
}
