package planetarium;

import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;

/** Event controller for the desktop view. */
public final class PlanetariumPanel extends JPanel {
    private final PlanetariumView view = new PlanetariumView();
    private Path selectedFolder;
    private String checkedPackageId;

    public PlanetariumPanel() {
        super(new BorderLayout()); add(view, BorderLayout.CENTER);
        view.browse.addActionListener(e -> chooseFolder());
        view.check.addActionListener(e -> checkPackage());
        view.start.addActionListener(e -> startSession());
        view.profile.addActionListener(e -> invalidateCheck());
    }

    private void chooseFolder() {
        JFileChooser chooser = new JFileChooser(); chooser.setDialogTitle("Выбери папку медиапакета");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); chooser.setAcceptAllFileFilterUsed(false);
        if (selectedFolder != null) chooser.setCurrentDirectory(selectedFolder.toFile());
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selectedFolder = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
            view.folder.setText(selectedFolder.toString()); invalidateCheck();
            view.status.setText("Папка выбрана. Запусти проверку.");
        }
    }

    private void invalidateCheck() {
        checkedPackageId = null; view.start.setEnabled(false);
        if (selectedFolder != null) view.status.setText("Изменения выбраны — проверь пакет заново.");
    }

    private void checkPackage() {
        if (selectedFolder == null || !Files.isDirectory(selectedFolder)) {
            view.status.setText("Сначала выбери существующую папку."); return;
        }
        Path folder = selectedFolder; Profile profile = (Profile) view.profile.getSelectedItem();
        view.check.setEnabled(false); view.start.setEnabled(false); checkedPackageId = null;
        view.status.setText("Проверка выполняется…"); view.log.setText("Читаю manifest.json и проверяю видео…\n");
        new SwingWorker<DesktopWorkflow.CheckResult, Void>() {
            @Override protected DesktopWorkflow.CheckResult doInBackground() throws Exception {
                return DesktopWorkflow.check(folder, profile);
            }
            @Override protected void done() {
                view.check.setEnabled(true);
                try {
                    var result = get(); checkedPackageId = result.packageId();
                    view.log.setText(String.join("\n", result.journal().lines())); view.log.setCaretPosition(0);
                    view.status.setText(result.passed() ? "Проверка пройдена — условный запуск разрешён." : "Ошибки найдены — запуск заблокирован.");
                    view.status.setForeground(result.passed() ? new java.awt.Color(24, 119, 86) : new java.awt.Color(181, 59, 70));
                    view.start.setEnabled(result.passed());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); view.status.setText("Проверка прервана.");
                } catch (ExecutionException e) { view.status.setText("Ошибка: " + DesktopWorkflow.rootMessage(e)); }
            }
        }.execute();
    }

    private void startSession() {
        if (checkedPackageId == null) return;
        String id = checkedPackageId; Profile profile = (Profile) view.profile.getSelectedItem();
        view.check.setEnabled(false); view.start.setEnabled(false); view.status.setText("Регистрирую условный запуск…");
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception { return DesktopWorkflow.start(id, profile); }
            @Override protected void done() {
                view.check.setEnabled(true);
                try {
                    view.status.setText("Сеанс записан (SIMULATED); команды оборудованию не отправлялись.");
                    view.log.append("\n\nСеанс " + get() + "\nСтатус: SIMULATED; команд реальному оборудованию нет.");
                    view.log.setCaretPosition(view.log.getDocument().getLength());
                } catch (Exception e) {
                    view.status.setText("Запуск не выполнен: " + DesktopWorkflow.rootMessage(e));
                }
            }
        }.execute();
    }
}
