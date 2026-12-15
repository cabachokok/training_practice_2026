package planetarium;

import javax.swing.JFrame;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;

/** Main desktop window. */
public final class PlanetariumWindow extends JFrame {
    public PlanetariumWindow() {
        super("Планетарий — проверка медиапакета");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(820, 620));
        setContentPane(new PlanetariumPanel());
        setSize(1040, 740);
        setLocationRelativeTo(null);
        getRootPane().putClientProperty("apple.awt.application.name", "Планетарий");
        UIManager.put("OptionPane.messageFont", new Font("Dialog", Font.PLAIN, 13));
    }
}
