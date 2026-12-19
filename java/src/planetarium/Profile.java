package planetarium;

import java.util.LinkedHashMap;
import java.util.Map;

/** Учебный профиль сеанса и требования выбранного зала к медиапакету. */
public record Profile(String id, String name, int brightness, int volume, String sceneOrder,
                      int minVideoWidth, int minVideoHeight, boolean audioRequired) {

    /** Демонстрационные профили; пороги не являются нормами реальных залов. */
    public static Map<String, Profile> standard() {
        Map<String, Profile> db = new LinkedHashMap<>();
        db.put("1", new Profile("1", "Детский сеанс", 80, 60, "1,2,3", 1920, 1080, false));
        db.put("2", new Profile("2", "Научный семинар", 40, 40, "3,1,2", 4096, 2160, true));
        return db;
    }

    public String parameter(String param) {
        return switch (param) {
            case "brightness" -> String.valueOf(brightness);
            case "volume" -> String.valueOf(volume);
            case "scene_order" -> sceneOrder;
            default -> throw new IllegalArgumentException("нет параметра " + param);
        };
    }
}
