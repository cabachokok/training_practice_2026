package planetarium;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.sql.SQLException;

/** Single desktop entry point for the integrated Java application. */
public final class App {
    private App() {}

    public static void main(String[] args) {
        try {
            SessionRepository.initialize();
        } catch (Exception e) {
            System.err.println("Не удалось открыть локальную базу SQLite: " + e.getMessage());
            System.exit(1);
        }
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (Exception ignored) { /* keep Swing's default look and feel */ }
            PlanetariumWindow window = new PlanetariumWindow();
            window.setVisible(true);
        });
    }
}
