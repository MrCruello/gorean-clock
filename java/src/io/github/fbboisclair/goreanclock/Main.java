package io.github.fbboisclair.goreanclock;

import java.awt.AWTException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

/** The window, the settings dialog and the tray icon. */
final class Main {
    private static final Color BACK = new Color(0x1D232A), CARD = new Color(0x28313A), TEXT = new Color(0xF0E8DC),
            MUTED = new Color(0x9CAAB4), ACCENT = new Color(0xE6A05C);
    private static final boolean GEORGIA =
            List.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()).contains("Georgia");
    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 13), LABEL = new Font(Font.SANS_SERIF, Font.PLAIN, 13),
            NUMBER = serif(52), DATE = serif(18);

    private final JFrame frame = new JFrame();
    private final JButton mode = new JButton(), language = new JButton(), refresh = new JButton(), options = new JButton();
    private final Face face = new Face();
    private final State state;
    private State.View shown;
    private TrayIcon tray;

    private static Font serif(int size) {
        return new Font(GEORGIA ? "Georgia" : Font.SERIF, Font.PLAIN, size);
    }

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Gorean Clock");
        // Smooth, regular text where Java draws the buttons itself.
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.boldMetal", "false");
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
                // Java's own look is used instead.
            }
            new Main();
        });
    }

    private Main() {
        Settings settings = new Settings(Settings.defaultFile(), Locale.getDefault().getLanguage().equals("fr"));
        IOException loadError = null;
        try {
            settings.load();
        } catch (IOException e) {
            loadError = e;
        }
        state = new State(settings, task -> SwingUtilities.invokeLater(() -> {
            task.run();
            update();
        }), e -> warn(frame, Texts.SAVE_FAILED, e.toString()));

        JPanel buttons = new JPanel(new GridLayout(1, 4, 12, 0));
        buttons.setBackground(BACK);
        buttons.setBorder(BorderFactory.createEmptyBorder(8, 20, 16, 20));
        for (JButton b : new JButton[] {mode, language, refresh, options}) buttons.add(b);
        mode.addActionListener(e -> {
            settings.sun = !settings.sun;
            state.save();
            update();
        });
        language.addActionListener(e -> {
            settings.french = !settings.french;
            state.save();
            update();
        });
        refresh.addActionListener(e -> {
            state.refresh();
            update();
        });
        options.addActionListener(e -> openSettings());

        Image icon = icon();
        frame.setIconImage(icon);
        frame.add(face);
        frame.add(buttons, BorderLayout.SOUTH);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        state.poll();
        addTray(icon);
        update();
        frame.pack();
        frame.setResizable(false);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        if (loadError != null) warn(frame, Texts.LOAD_FAILED, loadError.toString());
        new Timer(150, e -> {
            state.poll();
            update();
        }).start();
    }

    private static Image icon() {
        try (var in = Main.class.getResourceAsStream("icon.png")) {
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private void warn(java.awt.Component parent, Texts t, String detail) {
        JOptionPane.showMessageDialog(parent, state.text(t) + detail, state.text(Texts.TITLE), JOptionPane.WARNING_MESSAGE);
    }

    private void show() {
        frame.setVisible(true);
        frame.setExtendedState(Frame.NORMAL);
        frame.toFront();
    }

    private void addTray(Image icon) {
        if (!SystemTray.isSupported()) return;
        MenuItem open = new MenuItem(), quit = new MenuItem();
        open.addActionListener(e -> show());
        quit.addActionListener(e -> System.exit(0));
        PopupMenu menu = new PopupMenu();
        menu.add(open);
        menu.add(quit);
        TrayIcon t = new TrayIcon(icon, "", menu);
        t.setImageAutoSize(true);
        t.addActionListener(e -> show());
        try {
            SystemTray.getSystemTray().add(t);
        } catch (AWTException e) {
            return; // the window alone is enough
        }
        tray = t;
        // Elsewhere, minimizing already has its own place and the tray may be invisible.
        if (System.getProperty("os.name").startsWith("Windows")) {
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowIconified(WindowEvent e) {
                    frame.setVisible(false);
                }
            });
        }
    }

    /** Recomputes the display and redraws what changed. */
    private void update() {
        State.View v = state.view();
        if (v.equals(shown)) return;
        shown = v;
        set(mode, v.sun() ? Texts.SHOW_ZONE : Texts.SHOW_SUN);
        set(language, Texts.OTHER_LANGUAGE);
        set(refresh, Texts.REFRESH);
        set(options, Texts.SETTINGS);
        mode.setEnabled(v.canSun());
        String title = state.text(Texts.TITLE);
        if (!title.equals(frame.getTitle())) frame.setTitle(title);
        face.repaint();
        if (tray == null) return;
        State.Panel p = v.local();
        String tip = p.ahn() + " Ahn " + p.ehn() + " Ehn\n" + p.day() + " " + p.period();
        if (tip.equals(tray.getToolTip())) return;
        tray.setToolTip(tip);
        tray.getPopupMenu().getItem(0).setLabel(state.text(Texts.OPEN));
        tray.getPopupMenu().getItem(1).setLabel(state.text(Texts.QUIT));
    }

    private void set(JButton b, Texts t) {
        String s = state.text(t);
        if (!s.equals(b.getText())) b.setText(s);
    }

    /** The two panels and the two status lines. */
    private final class Face extends JComponent {
        Face() {
            setPreferredSize(new Dimension(780, 356));
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics g1) {
            Graphics2D g = (Graphics2D) g1.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(BACK);
            g.fillRect(0, 0, getWidth(), getHeight());
            panel(g, 20, shown.local());
            panel(g, 396, shown.universal());
            text(g, LABEL, MUTED, shown.place(), 24, 308, 736, 22, false);
            text(g, LABEL, MUTED, shown.clock(), 24, 332, 736, 22, false);
            g.dispose();
        }

        private void panel(Graphics2D g, int x, State.Panel p) {
            int w = 364;
            g.setColor(CARD);
            g.fillRoundRect(x, 20, w, 274, 12, 12);
            text(g, TITLE, ACCENT, p.title(), x, 34, w, 20, true);
            text(g, LABEL, MUTED, p.source(), x, 54, w, 20, true);
            String[][] units = {{p.ahn(), "Ahn"}, {p.ehn(), "Ehn"}, {p.ihn(), "Ihn"}};
            for (int i = 0; i < 3; i++) {
                text(g, NUMBER, TEXT, units[i][0], x + 32 + i * 100, 78, 100, 70, true);
                text(g, LABEL, ACCENT, units[i][1], x + 32 + i * 100, 148, 100, 20, true);
            }
            text(g, DATE, TEXT, p.day(), x, 178, w, 27, true);
            text(g, DATE, TEXT, p.period(), x, 205, w, 27, true);
            text(g, DATE, TEXT, p.year(), x, 232, w, 27, true);
            text(g, LABEL, MUTED, p.earth(), x, 266, w, 20, true);
        }

        /** Draws one line, made smaller if it is too wide, because fonts differ between systems. */
        private void text(Graphics2D g, Font font, Color color, String s, int x, int y, int w, int h, boolean center) {
            FontMetrics m = g.getFontMetrics(font);
            int room = center ? w - 16 : w;
            if (m.stringWidth(s) > room) {
                m = g.getFontMetrics(font.deriveFont((float) font.getSize() * room / m.stringWidth(s)));
            }
            g.setFont(m.getFont());
            g.setColor(color);
            g.drawString(s, center ? x + (w - m.stringWidth(s)) / 2 : x, y + (h - m.getHeight()) / 2 + m.getAscent());
        }
    }

    private void openSettings() {
        Settings s = state.settings;
        Place p = state.place(); // starts from the detected place
        if (p == null) p = new Place("", Double.NaN, "");
        String lon = Double.isNaN(p.longitude()) ? "" : "" + p.longitude();
        JCheckBox auto = new JCheckBox(state.text(Texts.AUTO_PLACE), !s.manual);
        JTextField name = new JTextField(p.name(), 16), zone = new JTextField(p.zone(), 16),
                longitude = new JTextField(s.french ? lon.replace('.', ',') : lon, 16),
                server = new JTextField(s.server, 16), offset = new JTextField("" + s.yearOffset, 16);
        Runnable enable = () -> {
            for (JTextField f : new JTextField[] {name, longitude, zone}) f.setEnabled(!auto.isSelected());
        };
        auto.addActionListener(e -> enable.run());
        enable.run();

        JDialog d = new JDialog(frame, state.text(Texts.TITLE), true);
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 16, 4, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridwidth = 2;
        c.gridx = 0;
        form.add(auto, c);
        form.add(new JLabel(state.text(Texts.HINT)), c);
        c.gridwidth = 1;
        Object[][] rows = {{Texts.NAME, name}, {Texts.LONGITUDE, longitude}, {Texts.ZONE, zone},
            {Texts.SERVER, server}, {Texts.OFFSET, offset}};
        for (Object[] r : rows) {
            JLabel label = new JLabel(state.text((Texts) r[0]));
            label.setLabelFor((JTextField) r[1]);
            c.gridx = 0;
            c.weightx = 0;
            form.add(label, c);
            c.gridx = 1;
            c.weightx = 1;
            form.add((JTextField) r[1], c);
        }

        JButton ok = new JButton("OK"), cancel = new JButton(state.text(Texts.CANCEL));
        cancel.addActionListener(e -> d.dispose());
        ok.addActionListener(e -> {
            Place own = s.own;
            if (!auto.isSelected()) {
                double l = number(longitude.getText().trim().replace(',', '.'));
                if (!Place.valid(l)) {
                    reject(d, longitude, Texts.BAD_LONGITUDE);
                    return;
                }
                String z = zone.getText().trim();
                if (!z.isEmpty() && !Place.validZone(z)) {
                    reject(d, zone, Texts.BAD_ZONE);
                    return;
                }
                own = new Place(name.getText().trim(), l, z);
            }
            if (!offset.getText().trim().matches("[0-9]{1,5}")) {
                reject(d, offset, Texts.BAD_OFFSET);
                return;
            }
            s.own = own;
            s.manual = !auto.isSelected();
            s.yearOffset = Integer.parseInt(offset.getText().trim());
            s.server = server.getText().trim();
            d.dispose();
            state.save();
            state.refresh();
            update();
        });
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 12));
        south.add(ok);
        south.add(cancel);
        d.add(form);
        d.add(south, BorderLayout.SOUTH);
        d.getRootPane().setDefaultButton(ok);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                javax.swing.KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.pack();
        d.setResizable(false);
        d.setLocationRelativeTo(frame);
        d.setVisible(true);
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private void reject(JDialog d, JTextField field, Texts message) {
        warn(d, message, "");
        field.requestFocusInWindow();
    }
}
