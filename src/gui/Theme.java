package gui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;

public class Theme {
    // Modern Instagram-inspired Web Palette
    public static final Color BG_LIGHT = new Color(250, 250, 250);          // #FAFAFA Clean Web Canvas
    public static final Color CARD_WHITE = new Color(255, 255, 255);        // #FFFFFF Crisp White Card
    public static final Color BORDER_GRAY = new Color(219, 219, 219);       // #DBDBDB Subtle Card Border
    public static final Color PRIMARY_PINK = new Color(225, 48, 108);       // #E1306C Instagram Rose
    public static final Color PRIMARY_HOVER = new Color(200, 35, 92);
    public static final Color SECONDARY_PURPLE = new Color(131, 58, 180);   // #833AB4 Royal Purple
    public static final Color SOFT_ACCENT = new Color(253, 236, 242);       // Soft Rose Tint
    public static final Color TEXT_DARK = new Color(38, 38, 38);            // #262626
    public static final Color TEXT_MUTED = new Color(142, 142, 142);        // #8E8E8E

    public static final Font TITLE_FONT = new Font("Segoe UI", Font.BOLD, 24);
    public static final Font SUBTITLE_FONT = new Font("Segoe UI", Font.BOLD, 14);
    public static final Font BODY_FONT = new Font("Segoe UI", Font.PLAIN, 13);

    public static JButton primaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setBackground(PRIMARY_PINK);
        btn.setForeground(Color.WHITE);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btn.setFocusPainted(false);
        btn.setBorder(new EmptyBorder(8, 16, 8, 16));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { btn.setBackground(PRIMARY_HOVER); }
            @Override public void mouseExited(MouseEvent e) { btn.setBackground(PRIMARY_PINK); }
        });
        return btn;
    }

    public static JButton secondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setBackground(SOFT_ACCENT);
        btn.setForeground(PRIMARY_PINK);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setFocusPainted(false);
        btn.setBorder(new EmptyBorder(7, 14, 7, 14));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return btn;
    }

    public static JButton navButton(String text, boolean active) {
        JButton btn = new JButton(text);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setMaximumSize(new Dimension(200, 42));
        btn.setPreferredSize(new Dimension(200, 42));
        btn.setBackground(active ? SOFT_ACCENT : CARD_WHITE);
        btn.setForeground(active ? PRIMARY_PINK : TEXT_DARK);
        btn.setFont(new Font("Segoe UI", active ? Font.BOLD : Font.PLAIN, 14));
        btn.setFocusPainted(false);
        btn.setBorder(new EmptyBorder(8, 16, 8, 16));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        if (!active) {
            btn.addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { btn.setBackground(BG_LIGHT); }
                @Override public void mouseExited(MouseEvent e) { btn.setBackground(CARD_WHITE); }
            });
        }
        return btn;
    }

    public static JPanel createAvatar(String username, int size) {
        String initial = (username != null && !username.isEmpty())
                ? username.substring(0, 1).toUpperCase() : "U";
        JPanel avatar = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                GradientPaint gp = new GradientPaint(0, 0, PRIMARY_PINK, size, size, SECONDARY_PURPLE);
                g2.setPaint(gp);
                g2.fill(new Ellipse2D.Double(0, 0, size, size));
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Segoe UI", Font.BOLD, size / 2));
                FontMetrics fm = g2.getFontMetrics();
                int x = (size - fm.stringWidth(initial)) / 2;
                int y = (size - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(initial, x, y);
                g2.dispose();
            }
        };
        avatar.setOpaque(false);
        avatar.setPreferredSize(new Dimension(size, size));
        avatar.setMinimumSize(new Dimension(size, size));
        avatar.setMaximumSize(new Dimension(size, size));
        return avatar;
    }

    public static void styleTextField(JTextField field) {
        field.setFont(BODY_FONT);
        field.setBackground(BG_LIGHT);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_GRAY, 1),
                new EmptyBorder(7, 12, 7, 12)
        ));
    }
}
