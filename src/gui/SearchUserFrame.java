package gui;

import model.Post;
import model.User;
import model.UserProfile;
import service.*;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class SearchUserFrame extends JFrame {

    private String currentUser;
    private JTextField searchField;
    private JPanel resultPanel;

    public SearchUserFrame(String currentUser) {
        this.currentUser = currentUser;

        setTitle("She Instagram - Explore & Search Users");
        setSize(720, 650);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBackground(Theme.BG_LIGHT);
        mainPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 5));
        topBar.setBackground(Theme.BG_LIGHT);

        JLabel lbl = new JLabel("Search Name / Username:");
        lbl.setFont(Theme.SUBTITLE_FONT);
        topBar.add(lbl);

        searchField = new JTextField(18);
        Theme.styleTextField(searchField);

        JButton searchBtn = Theme.primaryButton("Search");

        topBar.add(searchField);
        topBar.add(searchBtn);

        mainPanel.add(topBar, BorderLayout.NORTH);

        resultPanel = new JPanel();
        resultPanel.setLayout(new BoxLayout(resultPanel, BoxLayout.Y_AXIS));
        resultPanel.setBackground(Theme.BG_LIGHT);

        JScrollPane scroll = new JScrollPane(resultPanel);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

        mainPanel.add(scroll, BorderLayout.CENTER);

        searchField.getDocument().addDocumentListener(new DocumentListener() {

            public void insertUpdate(DocumentEvent e) {
                showMatchingUsers(searchField.getText().trim());
            }

            public void removeUpdate(DocumentEvent e) {
                showMatchingUsers(searchField.getText().trim());
            }

            public void changedUpdate(DocumentEvent e) {
                showMatchingUsers(searchField.getText().trim());
            }
        });

        searchBtn.addActionListener(
                e -> showMatchingUsers(searchField.getText().trim()));

        JButton backBtn = Theme.secondaryButton("Back to Home");

        backBtn.addActionListener(e -> {
            new HomeFrame(currentUser);
            dispose();
        });

        mainPanel.add(backBtn, BorderLayout.SOUTH);

        showMatchingUsers("");

        add(mainPanel);
        setVisible(true);
    }

    private void showMatchingUsers(String query) {

        resultPanel.removeAll();

        UserService userService = new UserService();
        List<User> allUsers = userService.getAllUsers();
        List<User> matches = new ArrayList<>();

        String q = query.toLowerCase();

        for (User u : allUsers) {

            if (u.getUsername().equalsIgnoreCase(currentUser)) {
                continue;
            }

            if (q.isEmpty()
                    || u.getUsername().toLowerCase().contains(q)
                    || u.getFullName().toLowerCase().contains(q)) {

                matches.add(u);
            }
        }

        if (matches.isEmpty()) {

            JLabel none = new JLabel(
                    q.isEmpty()
                            ? "No other users registered yet."
                            : "No users found matching '" + query + "'");

            none.setFont(Theme.BODY_FONT);
            resultPanel.add(none);

        } else {

            JLabel countLbl = new JLabel(
                    "Other Users (" + matches.size() + ")");

            countLbl.setFont(Theme.SUBTITLE_FONT);
            countLbl.setForeground(Theme.SECONDARY_PURPLE);
            countLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

            resultPanel.add(countLbl);
            resultPanel.add(Box.createVerticalStrut(8));

            for (User u : matches) {

                JPanel row = new JPanel(new BorderLayout(10, 5));
                row.setBackground(Theme.CARD_WHITE);
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 55));

                row.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(
                                new Color(235, 195, 210)),
                        BorderFactory.createEmptyBorder(8, 12, 8, 12)
                ));

                JLabel info = new JLabel(
                        u.getFullName() + " (@" + u.getUsername() + ")");

                info.setFont(Theme.SUBTITLE_FONT);
                row.add(info, BorderLayout.CENTER);

                JButton viewBtn = Theme.primaryButton("View Profile");

                viewBtn.addActionListener(
                        e -> openSingleUserProfile(u.getUsername()));

                row.add(viewBtn, BorderLayout.EAST);

                resultPanel.add(row);
                resultPanel.add(Box.createVerticalStrut(6));
            }
        }

        resultPanel.revalidate();
        resultPanel.repaint();
    }

    private void openSingleUserProfile(String targetUsername) {

        resultPanel.removeAll();

        ProfileService profileService = new ProfileService();
        ProfileProxy proxy = new ProfileProxy();

        UserProfile targetProfile = proxy.getProfileDetails(targetUsername);
        UserProfile myProfile = proxy.getProfileDetails(currentUser);

        JButton backToListBtn =
                Theme.secondaryButton("<- Back to Search Results");

        backToListBtn.setAlignmentX(Component.LEFT_ALIGNMENT);

        backToListBtn.addActionListener(
                e -> showMatchingUsers(searchField.getText().trim()));

        resultPanel.add(backToListBtn);
        resultPanel.add(Box.createVerticalStrut(10));

        if (targetProfile == null || myProfile == null) {

            resultPanel.add(new JLabel("Profile not available."));
            resultPanel.revalidate();
            resultPanel.repaint();
            return;
        }

        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setBackground(Theme.CARD_WHITE);

        card.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel nameLbl = new JLabel(
                targetProfile.getFullName()
                        + " (@" + targetUsername + ") - "
                        + (targetProfile.isPrivate()
                        ? "[PRIVATE]" : "[PUBLIC]"));

        nameLbl.setFont(new Font("Arial", Font.BOLD, 17));
        nameLbl.setForeground(Theme.PRIMARY_PINK);
        nameLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        card.add(nameLbl);

        JLabel bioLbl = new JLabel("Bio: " + targetProfile.getBio());
        bioLbl.setFont(Theme.BODY_FONT);
        bioLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        card.add(bioLbl);
        card.add(Box.createVerticalStrut(10));

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        btnRow.setBackground(Theme.CARD_WHITE);
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        boolean isFollowing = targetProfile.isFollower(currentUser);
        boolean isRequested =
                targetProfile.getPendingRequests().contains(currentUser);

        boolean isBlocked = myProfile.isBlocked(targetUsername);

        JButton followBtn = Theme.primaryButton(
                isFollowing ? "Unfollow"
                        : isRequested ? "Request Sent"
                        : targetProfile.isPrivate()
                        ? "Request to Follow" : "Follow");

        followBtn.setEnabled(!isRequested && !isBlocked);

        followBtn.addActionListener(e -> {

            if (isFollowing) {

                targetProfile.removeFollower(currentUser);
                myProfile.removeFollowing(targetUsername);

                profileService.saveProfile(targetProfile);
                profileService.saveProfile(myProfile);

                JOptionPane.showMessageDialog(
                        this, "Unfollowed @" + targetUsername);

            } else if (targetProfile.isPrivate()) {

                targetProfile.addPendingRequest(currentUser);
                profileService.saveProfile(targetProfile);

                new NotificationService().notifyFollow(
                        targetUsername, currentUser, true);

                JOptionPane.showMessageDialog(this, "Follow request sent!");

            } else {

                targetProfile.addFollower(currentUser);
                myProfile.addFollowing(targetUsername);

                profileService.saveProfile(targetProfile);
                profileService.saveProfile(myProfile);

                new NotificationService().notifyFollow(
                        targetUsername, currentUser, false);

                JOptionPane.showMessageDialog(
                        this, "Now following @" + targetUsername);
            }

            openSingleUserProfile(targetUsername);
        });

        JButton blockBtn = Theme.secondaryButton(
                isBlocked ? "Unblock User" : "Block User");

        blockBtn.addActionListener(e -> {

            if (isBlocked) {

                myProfile.unblockUser(targetUsername);

                JOptionPane.showMessageDialog(
                        this, "Unblocked @" + targetUsername);

            } else {

                myProfile.blockUser(targetUsername);

                targetProfile.removeFollower(currentUser);
                targetProfile.removeFollowing(currentUser);

                profileService.saveProfile(targetProfile);

                JOptionPane.showMessageDialog(
                        this, "Blocked @" + targetUsername);
            }

            profileService.saveProfile(myProfile);
            openSingleUserProfile(targetUsername);
        });

        btnRow.add(followBtn);
        btnRow.add(blockBtn);

        btnRow.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, btnRow.getPreferredSize().height));

        card.add(btnRow);
        card.add(Box.createVerticalStrut(15));

        if (proxy.canViewPosts(currentUser, targetUsername)) {

            JLabel postsTitle = new JLabel("Posts");
            postsTitle.setFont(Theme.SUBTITLE_FONT);
            postsTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

            card.add(postsTitle);
            card.add(Box.createVerticalStrut(10));

            List<Post> posts =
                    new PostService().getPostsByUser(targetUsername);

            if (posts.isEmpty()) {

                card.add(new JLabel("No posts yet."));

            } else {

                for (Post p : posts) {
                    card.add(createPostCard(p, targetUsername));
                    card.add(Box.createVerticalStrut(12));
                }
            }

        } else {

            JLabel deniedLbl = new JLabel(
                    proxy.getAccessDeniedReason(currentUser, targetUsername));

            deniedLbl.setForeground(Color.RED);
            deniedLbl.setFont(Theme.SUBTITLE_FONT);

            card.add(deniedLbl);
        }

        card.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, card.getPreferredSize().height));

        resultPanel.add(card);

        resultPanel.revalidate();
        resultPanel.repaint();
    }

    private JPanel createPostCard(Post post, String targetUsername) {

        PostService postService = new PostService();

        JPanel postCard = new JPanel();
        postCard.setLayout(new BoxLayout(postCard, BoxLayout.Y_AXIS));
        postCard.setBackground(Theme.CARD_WHITE);
        postCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        postCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_GRAY),
                BorderFactory.createEmptyBorder(15, 15, 15, 15)
        ));

        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setBackground(Theme.CARD_WHITE);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);

        header.add(Theme.createAvatar(post.getUsername(), 36));

        JLabel author = new JLabel("@" + post.getUsername());
        author.setFont(Theme.SUBTITLE_FONT);

        header.add(author);

        header.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, header.getPreferredSize().height));

        postCard.add(header);
        postCard.add(Box.createVerticalStrut(10));

        for (String path : post.getImagePaths()) {

            if (path == null || path.isEmpty() || !new File(path).isFile()) {

                postCard.add(new JLabel("Image not available"));
                continue;
            }

            java.awt.image.BufferedImage rendered = post.renderImage(path, 420, 280);
            if (rendered == null) continue;

            JLabel imageLabel = new JLabel(new ImageIcon(rendered));
            imageLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

            imageLabel.setBorder(
                    BorderFactory.createLineBorder(Theme.BORDER_GRAY));

            postCard.add(imageLabel);
            postCard.add(Box.createVerticalStrut(10));
        }

        if (!post.getCaption().isEmpty()) {

            JTextArea caption = new JTextArea(post.getCaption());
            caption.setColumns(26);
            caption.setLineWrap(true);
            caption.setWrapStyleWord(true);
            caption.setEditable(false);
            caption.setOpaque(false);
            caption.setFont(Theme.BODY_FONT);
            caption.setAlignmentX(Component.LEFT_ALIGNMENT);

            postCard.add(caption);
            postCard.add(Box.createVerticalStrut(8));
        }

        JPanel actions = new JPanel(
                new FlowLayout(FlowLayout.LEFT, 8, 0));

        actions.setBackground(Theme.CARD_WHITE);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);

        boolean liked = postService.hasUserLiked(post.getId(), currentUser);

        JButton likeBtn = liked
                ? Theme.primaryButton("Liked (" + post.getLikes() + ")")
                : Theme.secondaryButton("Like (" + post.getLikes() + ")");

        likeBtn.addActionListener(e -> {

            if (!canInteract(targetUsername)) return;

            postService.toggleLike(post.getId(), currentUser);
            openSingleUserProfile(targetUsername);
        });

        JButton commentBtn = Theme.secondaryButton("Comment");

        commentBtn.addActionListener(e -> {

            if (!canInteract(targetUsername)) return;

            String text = JOptionPane.showInputDialog(
                    this, "Write a comment:");

            if (text != null && !text.trim().isEmpty()) {

                postService.addComment(
                        post.getId(), currentUser, text.trim());

                openSingleUserProfile(targetUsername);
            }
        });

        JButton reportBtn = Theme.secondaryButton("Report");
        reportBtn.setForeground(Color.RED);

        reportBtn.addActionListener(e -> {

            if (!canInteract(targetUsername)) return;

            String result = postService.reportPost(post.getId(), currentUser);
            JOptionPane.showMessageDialog(this, result);

            openSingleUserProfile(targetUsername);
        });

        actions.add(likeBtn);
        actions.add(commentBtn);
        actions.add(reportBtn);

        actions.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, actions.getPreferredSize().height));

        postCard.add(actions);

        if (!post.getComments().isEmpty()) {

            postCard.add(Box.createVerticalStrut(8));

            JLabel commentsTitle = new JLabel("Comments");
            commentsTitle.setFont(Theme.SUBTITLE_FONT);
            commentsTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

            postCard.add(commentsTitle);

            for (String comment : post.getComments()) {

                JPanel commentRow = new JPanel(new BorderLayout(8, 4));
                commentRow.setBackground(Theme.BG_LIGHT);
                commentRow.setAlignmentX(Component.LEFT_ALIGNMENT);

                boolean hidden = postService.containsBannedWord(comment);

                JTextArea commentText = new JTextArea(
                        hidden
                                ? "[Comment hidden due to banned words]"
                                : comment);

                commentText.setColumns(22);
                commentText.setLineWrap(true);
                commentText.setWrapStyleWord(true);
                commentText.setEditable(false);
                commentText.setOpaque(false);
                commentText.setFont(Theme.BODY_FONT);

                commentRow.add(commentText, BorderLayout.CENTER);

                if (!hidden) {

                    JButton reportComment = new JButton("Report");
                    reportComment.setForeground(Color.RED);

                    reportComment.addActionListener(e -> {

                        if (!canInteract(targetUsername)) return;

                        String result = postService.reportComment(post.getId(), currentUser, comment);
                        JOptionPane.showMessageDialog(this, result);

                        openSingleUserProfile(targetUsername);
                    });

                    commentRow.add(reportComment, BorderLayout.EAST);
                }

                commentRow.setMaximumSize(new Dimension(
                        Integer.MAX_VALUE,
                        commentRow.getPreferredSize().height));

                postCard.add(commentRow);
                postCard.add(Box.createVerticalStrut(5));
            }
        }

        postCard.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, postCard.getPreferredSize().height));

        return postCard;
    }

    private boolean canInteract(String targetUsername) {

        if (new ProfileProxy().canViewPosts(currentUser, targetUsername)) {
            return true;
        }

        JOptionPane.showMessageDialog(
                this, "You cannot access this post.");

        openSingleUserProfile(targetUsername);
        return false;
    }
}