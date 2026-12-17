package gui;

import model.UserProfile;
import service.NotificationService;
import service.ProfileService;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class NotificationsFrame extends JFrame {

    public NotificationsFrame(String username) {
        setTitle("She Instagram — Notifications (@" + username + ")");
        setSize(720, 640);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout(0, 0));
        mainPanel.setBackground(Theme.BG_LIGHT);

        // Top Bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(Theme.CARD_WHITE);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER_GRAY),
                BorderFactory.createEmptyBorder(14, 24, 14, 24)
        ));
        JLabel title = new JLabel("Notifications & Follow Requests");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(Theme.TEXT_DARK);
        topBar.add(title, BorderLayout.WEST);

        JButton backBtn = Theme.secondaryButton("← Back to Home");
        backBtn.addActionListener(e -> { new HomeFrame(username); dispose(); });
        topBar.add(backBtn, BorderLayout.EAST);
        mainPanel.add(topBar, BorderLayout.NORTH);

        JPanel contentPanel = new JPanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setBackground(Theme.BG_LIGHT);
        contentPanel.setBorder(BorderFactory.createEmptyBorder(20, 28, 20, 28));

        // Section 1: Pending Follow Requests
        ProfileService profileService = new ProfileService();
        UserProfile myProfile = profileService.getProfile(username);

        JLabel reqHeader = new JLabel("Pending Follow Requests");
        reqHeader.setFont(new Font("Segoe UI", Font.BOLD, 15));
        reqHeader.setForeground(Theme.TEXT_DARK);
        reqHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        contentPanel.add(reqHeader);
        contentPanel.add(Box.createVerticalStrut(10));

        if (myProfile != null && !myProfile.getPendingRequests().isEmpty()) {
            for (String requester : myProfile.getPendingRequests()) {
                JPanel row = new JPanel(new BorderLayout(12, 0));
                row.setBackground(Theme.CARD_WHITE);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                row.setMaximumSize(new Dimension(640, 56));
                row.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(Theme.BORDER_GRAY, 1),
                        BorderFactory.createEmptyBorder(10, 14, 10, 14)
                ));

                JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
                left.setOpaque(false);
                left.add(Theme.createAvatar(requester, 32));
                JLabel lbl = new JLabel("@" + requester + " wants to follow you");
                lbl.setFont(Theme.BODY_FONT);
                lbl.setForeground(Theme.TEXT_DARK);
                left.add(lbl);
                row.add(left, BorderLayout.WEST);

                JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
                btns.setOpaque(false);
                JButton approveBtn = Theme.primaryButton("Approve");
                JButton rejectBtn = Theme.secondaryButton("Reject");

                approveBtn.addActionListener(e -> {
                    myProfile.approveRequest(requester);
                    profileService.saveProfile(myProfile);
                    UserProfile reqProfile = profileService.getProfile(requester);
                    if (reqProfile != null) {
                        reqProfile.addFollowing(username);
                        profileService.saveProfile(reqProfile);
                    }
                    JOptionPane.showMessageDialog(this, "Approved @" + requester);
                    new NotificationsFrame(username);
                    dispose();
                });

                rejectBtn.addActionListener(e -> {
                    myProfile.rejectRequest(requester);
                    profileService.saveProfile(myProfile);
                    new NotificationsFrame(username);
                    dispose();
                });

                btns.add(approveBtn);
                btns.add(rejectBtn);
                row.add(btns, BorderLayout.EAST);

                contentPanel.add(row);
                contentPanel.add(Box.createVerticalStrut(8));
            }
        } else {
            JLabel none = new JLabel("No pending follow requests.");
            none.setFont(Theme.BODY_FONT);
            none.setForeground(Theme.TEXT_MUTED);
            none.setAlignmentX(Component.LEFT_ALIGNMENT);
            contentPanel.add(none);
        }

        contentPanel.add(Box.createVerticalStrut(22));

        // Section 2: Activity Notifications
        JLabel notifHeader = new JLabel("Recent Activity");
        notifHeader.setFont(new Font("Segoe UI", Font.BOLD, 15));
        notifHeader.setForeground(Theme.TEXT_DARK);
        notifHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        contentPanel.add(notifHeader);
        contentPanel.add(Box.createVerticalStrut(10));

        NotificationService ns = new NotificationService();
        List<String> notifs = ns.getNotificationsForUser(username);
        if (notifs.isEmpty()) {
            JLabel none = new JLabel("No notifications yet.");
            none.setFont(Theme.BODY_FONT);
            none.setForeground(Theme.TEXT_MUTED);
            none.setAlignmentX(Component.LEFT_ALIGNMENT);
            contentPanel.add(none);
        } else {
            for (String n : notifs) {
                JPanel card = new JPanel(new BorderLayout());
                card.setBackground(Theme.CARD_WHITE);
                card.setAlignmentX(Component.LEFT_ALIGNMENT);
                card.setMaximumSize(new Dimension(640, 48));
                card.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(Theme.BORDER_GRAY, 1),
                        BorderFactory.createEmptyBorder(10, 14, 10, 14)
                ));
                JLabel lbl = new JLabel(n);
                lbl.setFont(Theme.BODY_FONT);
                lbl.setForeground(Theme.TEXT_DARK);
                card.add(lbl, BorderLayout.CENTER);
                contentPanel.add(card);
                contentPanel.add(Box.createVerticalStrut(8));
            }
        }

        JScrollPane scroll = new JScrollPane(contentPanel);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        mainPanel.add(scroll, BorderLayout.CENTER);

        add(mainPanel);
        setVisible(true);
    }
}
