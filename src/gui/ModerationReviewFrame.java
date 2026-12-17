package gui;

import model.ModerationReport;
import service.ModerationReviewService;
import javax.swing.*;
import java.awt.*;
import java.sql.SQLException;
import java.util.List;

public class ModerationReviewFrame extends JFrame {
    private final String username;
    private final ModerationReviewService service = new ModerationReviewService();
    private final JPanel reportsPanel = new JPanel();

    public ModerationReviewFrame(String username) {
        this.username = username;
        setTitle("She Instagram - Review Reports");
        setSize(850, 610);
        setMinimumSize(new Dimension(620, 400));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(Theme.BG_LIGHT);
        root.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JPanel top = new JPanel(new BorderLayout(12, 4));
        top.setOpaque(false);
        JLabel heading = new JLabel("Review Reports");
        heading.setFont(Theme.TITLE_FONT);
        heading.setForeground(Theme.TEXT_DARK);
        top.add(heading, BorderLayout.WEST);
        JButton back = Theme.secondaryButton("Back to Home");
        back.addActionListener(e -> { new HomeFrame(username); dispose(); });
        top.add(back, BorderLayout.EAST);
        JLabel hint = new JLabel("Review reports on your own posts and comments.");
        hint.setFont(Theme.BODY_FONT);
        hint.setForeground(Theme.TEXT_MUTED);
        top.add(hint, BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        reportsPanel.setLayout(new BoxLayout(reportsPanel, BoxLayout.Y_AXIS));
        reportsPanel.setOpaque(false);
        JScrollPane scroll = new JScrollPane(reportsPanel);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(Theme.BG_LIGHT);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        root.add(scroll, BorderLayout.CENTER);
        JButton refresh = Theme.secondaryButton("Refresh");
        refresh.addActionListener(e -> refreshReports());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.setOpaque(false);
        bottom.add(refresh);
        root.add(bottom, BorderLayout.SOUTH);

        add(root);
        refreshReports();
        setVisible(true);
    }

    private void refreshReports() {
        reportsPanel.removeAll();
        try {
            List<ModerationReport> reports = service.getPendingReports(username);
            if (reports.isEmpty()) {
                JLabel empty = new JLabel("No pending reports.");
                empty.setFont(Theme.BODY_FONT);
                empty.setForeground(Theme.TEXT_MUTED);
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                reportsPanel.add(empty);
            }
            for (ModerationReport report : reports) {
                reportsPanel.add(createReportCard(report));
                reportsPanel.add(Box.createVerticalStrut(12));
            }
        } catch (SQLException e) {
            JLabel error = new JLabel("Review reports could not be loaded. Check the database connection.");
            error.setForeground(Color.RED);
            reportsPanel.add(error);
        }
        reportsPanel.revalidate();
        reportsPanel.repaint();
    }

    private JPanel createReportCard(ModerationReport report) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Theme.CARD_WHITE);
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_GRAY),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)));

        JLabel title = new JLabel(report.type() + " reported by @" + report.reporter());
        title.setFont(Theme.SUBTITLE_FONT);
        title.setForeground(Theme.SECONDARY_PURPLE);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(title);
        card.add(Box.createVerticalStrut(6));
        String caption = report.postCaption().isEmpty() ? "(No caption)" : report.postCaption();
        JTextArea context = textArea("Post: " + caption + "  |  ID: " + report.postId());
        context.setForeground(Theme.TEXT_MUTED);
        card.add(context);
        JTextArea body = textArea(report.content().isEmpty() ? "(No caption)" : report.content());
        body.setForeground(Theme.TEXT_DARK);
        card.add(body);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton remove = Theme.primaryButton("Remove " + report.type());
        JButton dismiss = Theme.secondaryButton("Dismiss Report");
        remove.addActionListener(e -> resolve(report, true));
        dismiss.addActionListener(e -> resolve(report, false));
        actions.add(remove);
        actions.add(dismiss);
        card.add(Box.createVerticalStrut(8));
        card.add(actions);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
        return card;
    }

    private JTextArea textArea(String text) {
        JTextArea area = new JTextArea(text, 2, 40);
        area.setFont(Theme.BODY_FONT);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setEditable(false);
        area.setAlignmentX(Component.LEFT_ALIGNMENT);
        return area;
    }

    private void resolve(ModerationReport report, boolean remove) {
        if (remove && JOptionPane.showConfirmDialog(this,
                "Remove this " + report.type().toLowerCase(java.util.Locale.ROOT) + "?",
                "Confirm removal", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            boolean success = service.resolve(username, report.id(), remove);
            JOptionPane.showMessageDialog(this, success
                    ? (remove ? report.type() + " removed." : "Report dismissed. Content kept.")
                    : "This report is unavailable or does not belong to your account.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Review could not be saved. Please try again.");
        }
        refreshReports();
    }
}
