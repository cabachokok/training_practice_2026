package planetarium;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;

/** Visual components for the desktop workflow. */
final class PlanetariumView extends JPanel {
    static final Color INK = new Color(22, 36, 56);
    static final Color MUTED = new Color(106, 122, 143);
    static final Color BLUE = new Color(47, 112, 221);
    static final Color GREEN = new Color(25, 135, 101);
    private static final Color SURFACE = new Color(245, 248, 251);

    final JTextField folder = new JTextField();
    final JComboBox<Profile> profile = new JComboBox<>(Profile.standard().values().toArray(Profile[]::new));
    final JButton browse = new JButton("Выбрать папку");
    final JButton check = new JButton("Проверить пакет");
    final JButton start = new JButton("Пуск");
    final JLabel status = new JLabel("Сначала выберите папку с медиапакетом");
    final JTextArea log = new JTextArea();

    PlanetariumView() {
        super(new BorderLayout(0, 0));
        setBackground(SURFACE);
        add(header(), BorderLayout.NORTH);
        add(content(), BorderLayout.CENTER);
        setupControls();
    }

    private JPanel header() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(INK);
        bar.setBorder(new EmptyBorder(16, 34, 16, 34));
        JLabel brand = label("ПЛАНЕТАРИЙ", Color.WHITE, 14, Font.BOLD);
        bar.add(brand, BorderLayout.WEST);
        JLabel section = label("ПОДГОТОВКА СЕАНСА", new Color(171, 190, 211), 10, Font.BOLD);
        bar.add(section, BorderLayout.EAST);
        return bar;
    }

    private JPanel content() {
        JPanel body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(32, 34, 34, 34));
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.insets = new Insets(0, 0, 0, 22);
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        c.gridx = 0;
        c.weightx = 0.82;
        body.add(hero(), c);
        c.gridx = 1;
        c.weightx = 1.35;
        c.insets = new Insets(0, 0, 0, 0);
        body.add(form(), c);
        return body;
    }

    private JPanel hero() {
        JPanel hero = new HeroPanel();
        hero.setLayout(new javax.swing.BoxLayout(hero, javax.swing.BoxLayout.Y_AXIS));
        hero.setBorder(new EmptyBorder(30, 28, 28, 26));
        hero.add(label("ПЕРЕД НАЧАЛОМ ПОКАЗА", new Color(117, 231, 215), 10, Font.BOLD));
        JLabel title = label("Пакет готов\nк показу?", Color.WHITE, 30, Font.BOLD);
        title.setBorder(new EmptyBorder(17, 0, 12, 0));
        hero.add(title);
        hero.add(label("Проверьте состав и параметры\nмедиапакета перед запуском сеанса.",
                new Color(213, 226, 238), 13, Font.PLAIN));
        JPanel steps = new JPanel(new GridBagLayout());
        steps.setOpaque(false);
        steps.setBorder(new EmptyBorder(30, 0, 0, 0));
        addStep(steps, 0, "01", "Выберите профиль и папку");
        addStep(steps, 1, "02", "Проверьте файлы");
        addStep(steps, 2, "03", "Запустите сеанс");
        hero.add(steps);
        return hero;
    }

    private static void addStep(JPanel panel, int row, String number, String text) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridy = row; c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 17, 12);
        JLabel n = label(number, new Color(117, 231, 215), 11, Font.BOLD);
        panel.add(n, c);
        c.gridx = 1; c.insets = new Insets(0, 0, 17, 0);
        panel.add(label(text, new Color(226, 236, 245), 12, Font.PLAIN), c);
    }

    private JPanel form() {
        JPanel card = new JPanel(new BorderLayout(0, 19));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(224, 231, 239)), new EmptyBorder(24, 25, 22, 25)));

        JPanel top = new JPanel(new BorderLayout(0, 5));
        top.setOpaque(false);
        top.add(label("Новый сеанс", INK, 21, Font.BOLD), BorderLayout.NORTH);
        top.add(label("Выберите профиль и папку медиапакета для проверки.", MUTED, 12, Font.PLAIN), BorderLayout.SOUTH);
        card.add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 15));
        center.setOpaque(false);
        center.add(fields(), BorderLayout.NORTH);
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        log.setForeground(new Color(49, 66, 88));
        log.setBackground(new Color(249, 251, 253));
        log.setBorder(new EmptyBorder(12, 12, 12, 12));
        log.setText("Результаты проверки появятся здесь.");
        JScrollPane scroll = new JScrollPane(log);
        scroll.setPreferredSize(new Dimension(440, 220));
        scroll.setBorder(BorderFactory.createLineBorder(new Color(229, 235, 242)));
        center.add(scroll, BorderLayout.CENTER);
        card.add(center, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 12));
        bottom.setOpaque(false);
        status.setFont(new Font("Dialog", Font.BOLD, 12));
        status.setForeground(MUTED);
        bottom.add(status, BorderLayout.NORTH);
        JPanel actions = new JPanel(new GridBagLayout());
        actions.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
        c.insets = new Insets(0, 0, 0, 8);
        actions.add(check, c);
        c.gridx = 1; c.weightx = .48; c.insets = new Insets(0, 0, 0, 0);
        actions.add(start, c);
        bottom.add(actions, BorderLayout.SOUTH);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private JPanel fields() {
        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridy = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 7, 0);
        fields.add(label("Профиль показа", new Color(59, 75, 96), 12, Font.BOLD), c);
        c.gridy = 1; c.insets = new Insets(0, 0, 15, 0);
        fields.add(profile, c);
        c.gridy = 2; c.insets = new Insets(0, 0, 7, 0);
        fields.add(label("Папка медиапакета", new Color(59, 75, 96), 12, Font.BOLD), c);
        c.gridy = 3; c.insets = new Insets(0, 0, 6, 0);
        JPanel picker = new JPanel(new BorderLayout(9, 0));
        picker.setOpaque(false);
        folder.setEditable(false);
        folder.setToolTipText("Папка с manifest.json и видеофайлами");
        picker.add(folder, BorderLayout.CENTER);
        picker.add(browse, BorderLayout.EAST);
        fields.add(picker, c);
        c.gridy = 4; c.insets = new Insets(0, 0, 0, 0);
        fields.add(label("Нужны manifest.json и видео MP4 или MOV", MUTED, 10, Font.PLAIN), c);
        return fields;
    }

    private void setupControls() {
        profile.setFont(new Font("Dialog", Font.PLAIN, 12));
        profile.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focus) {
                JLabel item = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof Profile p) item.setText(p.name() + "  ·  порог " + p.minVideoWidth() + "×" + p.minVideoHeight()
                        + "  ·  аудио " + (p.audioRequired() ? "обязательно" : "не требуется"));
                item.setBorder(new EmptyBorder(7, 8, 7, 8));
                return item;
            }
        });
        folder.setFont(new Font("Dialog", Font.PLAIN, 11));
        folder.setBackground(new Color(249, 251, 253));
        folder.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(219, 227, 237)),
                new EmptyBorder(8, 9, 8, 9)));
        profile.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(219, 227, 237)),
                new EmptyBorder(4, 5, 4, 5)));
        styleButton(browse, new Color(237, 243, 249), new Color(51, 76, 106));
        styleButton(check, BLUE, Color.WHITE);
        styleButton(start, GREEN, Color.WHITE);
        start.setEnabled(false);
        browse.setPreferredSize(new Dimension(132, 38));
        check.setPreferredSize(new Dimension(180, 42));
        start.setPreferredSize(new Dimension(108, 42));
    }

    private static void styleButton(JButton button, Color background, Color foreground) {
        button.setUI(new BasicButtonUI());
        button.setFont(new Font("Dialog", Font.BOLD, 12));
        button.setBackground(background);
        button.setForeground(foreground);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(background.darker()), new EmptyBorder(8, 13, 8, 13)));
    }

    private static JLabel label(String text, Color color, int size, int style) {
        JLabel result = new JLabel("<html>" + text.replace("\n", "<br>") + "</html>");
        result.setForeground(color);
        result.setFont(new Font("Dialog", style, size));
        return result;
    }

    private static final class HeroPanel extends JPanel {
        HeroPanel() { setOpaque(false); }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, new Color(22, 43, 69), getWidth(), getHeight(), new Color(27, 91, 112)));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 22, 22);
            g.setColor(new Color(127, 231, 215, 23));
            g.fillOval(getWidth() - 132, getHeight() - 154, 230, 230);
            g.setColor(new Color(127, 231, 215, 40));
            g.drawOval(getWidth() - 108, getHeight() - 130, 182, 182);
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
