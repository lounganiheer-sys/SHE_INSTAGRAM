package gui;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

import model.Post;
import model.User;
import model.UserProfile;
import service.PostService;
import service.UserService;
import service.ProfileService;

public class ProfileFrame extends JFrame {

    public ProfileFrame(String username) {

        UserService userService = new UserService();
        ProfileService profileService = new ProfileService();
        PostService postService = new PostService();

        User user = userService.getUserByUsername(username);
        UserProfile profile = profileService.getProfile(username);

        if (user == null) {
            JOptionPane.showMessageDialog(this, "User not found!");
            dispose();
            return;
        }

        String fullName = user.getFullName();
        String bio = "Welcome to my profile!";
        String imagePath = "";
        boolean isPrivate = false;
        int followersCount = 0;
        int followingCount = 0;

        if (profile != null) {
            fullName = profile.getFullName();
            bio = profile.getBio();
            imagePath = profile.getImagePath();
            isPrivate = profile.isPrivate();
            followersCount = profile.getFollowers().size();
            followingCount = profile.getFollowing().size();
        }

        List<Post> myPosts = postService.getPostsByUser(username);

        setTitle("She Instagram - My Profile");
        setSize(640, 680);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(null);
        panel.setBackground(Theme.BG_LIGHT);

        JLabel heading = new JLabel("My Profile");
        heading.setFont(new Font("Arial", Font.BOLD, 26));
        heading.setForeground(Theme.PRIMARY_PINK);
        heading.setBounds(230, 15, 220, 40);
        panel.add(heading);

        JLabel picture = new JLabel("No Photo", SwingConstants.CENTER);
        picture.setBounds(40, 75, 110, 110);
        picture.setOpaque(true);
        picture.setBackground(Theme.CARD_WHITE);
        picture.setBorder(BorderFactory.createLineBorder(Theme.PRIMARY_PINK, 2));

        if (!imagePath.isEmpty() && new File(imagePath).exists()) {
            ImageIcon icon = new ImageIcon(imagePath);
            Image scaledImage = icon.getImage().getScaledInstance(110, 110, Image.SCALE_SMOOTH);
            picture.setText("");
            picture.setIcon(new ImageIcon(scaledImage));
        }
        panel.add(picture);

        JLabel name = new JLabel(fullName);
        name.setFont(new Font("Arial", Font.BOLD, 20));
        name.setForeground(Theme.TEXT_DARK);
        name.setBounds(175, 75, 380, 30);
        panel.add(name);

        JLabel userName = new JLabel("@" + username + "  |  " + (isPrivate ? "[Private Account]" : "[Public Account]"));
        userName.setFont(Theme.BODY_FONT);
        userName.setForeground(Theme.SECONDARY_PURPLE);
        userName.setBounds(175, 108, 380, 25);
        panel.add(userName);

        JLabel email = new JLabel(user.getEmail());
        email.setFont(Theme.BODY_FONT);
        email.setForeground(Theme.TEXT_MUTED);
        email.setBounds(175, 135, 380, 25);
        panel.add(email);

        JLabel stats = new JLabel("Posts: " + myPosts.size() + "       Followers: " + followersCount + "       Following: " + followingCount);
        stats.setFont(new Font("Arial", Font.BOLD, 15));
        stats.setForeground(Theme.PRIMARY_PINK);
        stats.setBounds(40, 205, 540, 30);
        panel.add(stats);

        JLabel bioLabel = new JLabel("Bio: " + bio);
        bioLabel.setFont(Theme.BODY_FONT);
        bioLabel.setForeground(Theme.TEXT_DARK);
        bioLabel.setBounds(40, 240, 540, 25);
        panel.add(bioLabel);

        JLabel postsHeading = new JLabel("My Posts (" + myPosts.size() + ")");
        postsHeading.setFont(new Font("Arial", Font.BOLD, 18));
        postsHeading.setForeground(Theme.TEXT_DARK);
        postsHeading.setBounds(40, 280, 250, 30);
        panel.add(postsHeading);

        JPanel postsListPanel = new JPanel();
        postsListPanel.setLayout(new BoxLayout(postsListPanel, BoxLayout.Y_AXIS));
        postsListPanel.setBackground(Theme.CARD_WHITE);

        if (myPosts.isEmpty()) {
            JLabel emptyPosts = new JLabel("  No posts yet. Click '+ New Post' on Home!");
            emptyPosts.setFont(Theme.BODY_FONT);
            emptyPosts.setForeground(Theme.TEXT_MUTED);
            postsListPanel.add(emptyPosts);
        } else {
            for (Post p : myPosts) {
                JPanel item = new JPanel(new BorderLayout(10, 5));
                item.setBackground(Theme.CARD_WHITE);
                item.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.SOFT_ACCENT),
                        BorderFactory.createEmptyBorder(8, 10, 8, 10)
                ));

                if (!p.getImagePaths().isEmpty() && !p.getImagePaths().get(0).isEmpty()
                        && new File(p.getImagePaths().get(0)).exists()) {
                    java.awt.image.BufferedImage rendered =
                            p.renderImage(p.getImagePaths().get(0), 60, 60);
                    if (rendered != null) {
                        item.add(new JLabel(new ImageIcon(rendered)), BorderLayout.WEST);
                    }
                }

                String rawDetails = p.getDisplayDetails();
                String cleanTags = rawDetails.contains("[")
                        ? rawDetails.substring(rawDetails.indexOf("["))
                        : "Original Photo";
                String cap = p.getCaption().isEmpty() ? "(No Caption)" : p.getCaption();

                JLabel details = new JLabel("<html><b>" + cap + "</b><br/>"
                        + "<font color='#833AB4'>" + cleanTags + "</font> | Likes: " + p.getLikes() + "</html>");
                details.setFont(Theme.BODY_FONT);
                item.add(details, BorderLayout.CENTER);
                postsListPanel.add(item);
            }
        }

        JScrollPane postsScroll = new JScrollPane(postsListPanel);
        postsScroll.setBounds(40, 315, 540, 230);
        postsScroll.setBorder(BorderFactory.createLineBorder(new Color(235, 195, 210)));
        panel.add(postsScroll);

        JButton editButton = Theme.primaryButton("Edit Profile");
        editButton.setBounds(40, 565, 255, 42);
        panel.add(editButton);

        JButton backButton = Theme.secondaryButton("Back to Home");
        backButton.setBounds(325, 565, 255, 42);
        panel.add(backButton);

        editButton.addActionListener(e -> {
            new EditProfileFrame(username);
            dispose();
        });

        backButton.addActionListener(e -> {
            new HomeFrame(username);
            dispose();
        });

        add(panel);
        setVisible(true);
    }
}