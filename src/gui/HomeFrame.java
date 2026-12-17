package gui;

import model.Post;
import service.PostService;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

public class HomeFrame extends JFrame {

    private String username;
    private PostService postService = new PostService();

    public HomeFrame(String username) {
        this.username = username;

        setTitle("She Instagram — Home (@" + username + ")");
        setSize(1020, 620);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout(0, 0));
        mainPanel.setBackground(Theme.BG_LIGHT);

        // Modern Web-Style Left Sidebar Navigation
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBackground(Theme.CARD_WHITE);
        sidebar.setPreferredSize(new Dimension(230, 0));
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.BORDER_GRAY),
                BorderFactory.createEmptyBorder(24, 15, 24, 15)
        ));

        JLabel brandTitle = new JLabel("She Instagram");
        brandTitle.setFont(new Font("Segoe UI", Font.BOLD, 22));
        brandTitle.setForeground(Theme.PRIMARY_PINK);
        brandTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(brandTitle);
        sidebar.add(Box.createVerticalStrut(28));

        JButton homeBtn = Theme.navButton("Home Feed", true);
        JButton searchBtn = Theme.navButton("Explore / Follow", false);
        JButton createPostBtn = Theme.navButton("+ New Post", false);
        JButton notifBtn = Theme.navButton("Notifications", false);
        JButton reviewBtn = Theme.navButton("Review Reports", false);
        JButton profileBtn = Theme.navButton("My Profile (@" + username + ")", false);
        JButton logoutBtn = Theme.navButton("Logout", false);

        sidebar.add(homeBtn);
        sidebar.add(Box.createVerticalStrut(6));
        sidebar.add(searchBtn);
        sidebar.add(Box.createVerticalStrut(6));
        sidebar.add(createPostBtn);
        sidebar.add(Box.createVerticalStrut(6));
        sidebar.add(notifBtn);
        sidebar.add(Box.createVerticalStrut(6));
        sidebar.add(reviewBtn);
        sidebar.add(Box.createVerticalStrut(6));
        sidebar.add(profileBtn);
        sidebar.add(Box.createVerticalGlue());
        sidebar.add(logoutBtn);

        createPostBtn.addActionListener(e -> { new CreatePostFrame(username); dispose(); });
        searchBtn.addActionListener(e -> { new SearchUserFrame(username); dispose(); });
        notifBtn.addActionListener(e -> { new NotificationsFrame(username); dispose(); });
        reviewBtn.addActionListener(e -> { new ModerationReviewFrame(username); dispose(); });
        profileBtn.addActionListener(e -> { new ProfileFrame(username); dispose(); });
        logoutBtn.addActionListener(e -> { new LoginFrame(); dispose(); });

        mainPanel.add(sidebar, BorderLayout.WEST);

        // Centered Web-Style Feed Column
        JPanel feedWrapper = new JPanel(new GridBagLayout());
        feedWrapper.setBackground(Theme.BG_LIGHT);

        JPanel feedPanel = new JPanel();
        feedPanel.setLayout(new BoxLayout(feedPanel, BoxLayout.Y_AXIS));
        feedPanel.setBackground(Theme.BG_LIGHT);

        feedPanel.setBorder(BorderFactory.createEmptyBorder(24, 10, 24, 10));

        List<Post> feedPosts = postService.getFeedForUser(username);
        if (feedPosts.isEmpty()) {
            JLabel empty = new JLabel("Your feed is empty! Click '+ New Post' or 'Explore / Follow' to see posts.");
            empty.setFont(Theme.SUBTITLE_FONT);
            empty.setForeground(Theme.TEXT_MUTED);
            feedPanel.add(empty);
        } else {
            for (Post p : feedPosts) {
                feedPanel.add(createPostCard(p));
                feedPanel.add(Box.createVerticalStrut(15));
            }
        }

        feedWrapper.add(feedPanel, new GridBagConstraints());
        JScrollPane scrollPane = new JScrollPane(feedWrapper);
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_ALWAYS);
        scrollPane.setBorder(null);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        mainPanel.add(scrollPane, BorderLayout.CENTER);

        add(mainPanel);
        setVisible(true);
    }

    private JPanel createPostCard(Post post) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Theme.CARD_WHITE);
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(540, 620));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_GRAY, 1),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
        ));

        // Header row with Avatar + Username + Decorator tags
        JPanel headerRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        headerRow.setBackground(Theme.CARD_WHITE);
        headerRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerRow.add(Theme.createAvatar(post.getUsername(), 36));

        JPanel userMeta = new JPanel();
        userMeta.setLayout(new BoxLayout(userMeta, BoxLayout.Y_AXIS));
        userMeta.setBackground(Theme.CARD_WHITE);

        JLabel header = new JLabel("@" + post.getUsername());
        header.setFont(new Font("Segoe UI", Font.BOLD, 14));
        header.setForeground(Theme.TEXT_DARK);
        userMeta.add(header);

        String rawDetails = post.getDisplayDetails();
        String cleanTags = rawDetails.contains("[")
                ? rawDetails.substring(rawDetails.indexOf("["))
                : "Original Photo";
        JLabel meta = new JLabel(cleanTags);
        meta.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        meta.setForeground(Theme.SECONDARY_PURPLE);
        userMeta.add(meta);

        headerRow.add(userMeta);
        card.add(headerRow);
        card.add(Box.createVerticalStrut(12));

        if (!post.getImagePaths().isEmpty()) {
            String firstImg = post.getImagePaths().get(0);
            if (!firstImg.isEmpty() && new File(firstImg).exists()) {
                java.awt.image.BufferedImage rendered = post.renderImage(firstImg, 490, 280);
                if (rendered != null) {
                    JLabel imgLbl = new JLabel(new ImageIcon(rendered));
                    imgLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
                    imgLbl.setBorder(BorderFactory.createLineBorder(Theme.BORDER_GRAY, 1));
                    card.add(imgLbl);
                    card.add(Box.createVerticalStrut(12));
                }
            }
        }

        if (!post.getCaption().isEmpty()) {
            JLabel captionLbl = new JLabel("<html><b>@" + post.getUsername() + "</b> " + post.getCaption() + "</html>");
            captionLbl.setFont(Theme.BODY_FONT);
            captionLbl.setForeground(Theme.TEXT_DARK);
            captionLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.add(captionLbl);
            card.add(Box.createVerticalStrut(10));
        }

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setBackground(Theme.CARD_WHITE);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);

        boolean alreadyLiked = postService.hasUserLiked(post.getId(), username);
        JButton likeBtn = alreadyLiked
                ? Theme.primaryButton("Liked (" + post.getLikes() + ")")
                : Theme.secondaryButton("Like (" + post.getLikes() + ")");

        likeBtn.addActionListener(e -> {
            postService.toggleLike(post.getId(), username);
            new HomeFrame(username);
            dispose();
        });

        JButton commentBtn = Theme.secondaryButton("Comment");
        commentBtn.addActionListener(e -> {
            String text = JOptionPane.showInputDialog(this, "Write a comment:");
            if (text != null && !text.trim().isEmpty()) {
                postService.addComment(post.getId(), username, text.trim());
                new HomeFrame(username);
                dispose();
            }
        });

        JButton reportPostBtn = new JButton("Report");
        reportPostBtn.setBackground(new Color(255, 235, 238));
        reportPostBtn.setForeground(Color.RED);
        reportPostBtn.setFocusPainted(false);
        reportPostBtn.addActionListener(e -> {
            String result = postService.reportPost(post.getId(), username);
            JOptionPane.showMessageDialog(this, result);
            new HomeFrame(username);
            dispose();
        });

        actions.add(likeBtn);
        actions.add(commentBtn);
        actions.add(reportPostBtn);
        card.add(actions);

        if (!post.getComments().isEmpty()) {
            card.add(Box.createVerticalStrut(8));
            for (String c : post.getComments()) {
                if (postService.containsBannedWord(c)) {
                    JLabel hiddenLbl = new JLabel("   [Comment hidden due to banned words]");
                    hiddenLbl.setForeground(Theme.TEXT_MUTED);
                    card.add(hiddenLbl);
                } else {
                    JPanel cRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
                    cRow.setBackground(Theme.BG_LIGHT);
                    JLabel cText = new JLabel(c);
                    cText.setFont(Theme.BODY_FONT);
                    cRow.add(cText);

                    JButton repCommBtn = new JButton("Report");
                    repCommBtn.setFont(new Font("Arial", Font.PLAIN, 10));
                    repCommBtn.setForeground(Color.RED);
                    repCommBtn.addActionListener(e -> {
                        String result = postService.reportComment(post.getId(), username, c);
                        JOptionPane.showMessageDialog(this, result);
                        new HomeFrame(username);
                        dispose();
                    });
                    cRow.add(repCommBtn);
                    card.add(cRow);
                }
            }
        }

        return card;
    }
}