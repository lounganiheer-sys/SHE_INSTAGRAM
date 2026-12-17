package gui;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;

import model.Post;
import model.User;
import model.UserProfile;
import service.PostService;
import service.UserService;
import service.ProfileService;

public class EditProfileFrame extends JFrame {

    private JTextField nameField;
    private JTextArea bioArea;
    private JLabel imageLabel;
    private JCheckBox privateCheckBox;

    private String username;
    private String imagePath = "";

    private ProfileService profileService = new ProfileService();
    private UserProfile profile;

    public EditProfileFrame(String username) {
        this.username = username;

        UserService userService = new UserService();
        User user = userService.getUserByUsername(username);

        if (user == null) {
            JOptionPane.showMessageDialog(this, "User not found!");
            dispose();
            return;
        }

        profile = profileService.getProfile(username);
        if (profile == null) {
            profile = new UserProfile(username, user.getFullName(), "", "");
        }

        setTitle("She Instagram — Edit Profile");
        setSize(500, 600);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(null);
        panel.setBackground(Theme.BG_LIGHT);

        JLabel heading = new JLabel("✨ Edit Profile", SwingConstants.CENTER);
        heading.setFont(Theme.TITLE_FONT);
        heading.setForeground(Theme.PRIMARY_PINK);
        heading.setBounds(100, 20, 300, 40);
        panel.add(heading);

        JLabel nameLabel = new JLabel("Full Name");
        nameLabel.setFont(Theme.SUBTITLE_FONT);
        nameLabel.setBounds(50, 75, 150, 25);
        panel.add(nameLabel);

        nameField = new JTextField(profile.getFullName());
        Theme.styleTextField(nameField);
        nameField.setBounds(50, 105, 380, 35);
        panel.add(nameField);

        JLabel bioLabel = new JLabel("Bio");
        bioLabel.setFont(Theme.SUBTITLE_FONT);
        bioLabel.setBounds(50, 155, 150, 25);
        panel.add(bioLabel);

        bioArea = new JTextArea(profile.getBio());
        bioArea.setLineWrap(true);
        bioArea.setWrapStyleWord(true);

        JScrollPane scrollPane = new JScrollPane(bioArea);
        scrollPane.setBounds(50, 185, 380, 70);
        panel.add(scrollPane);

        imagePath = profile.getImagePath();
        imageLabel = new JLabel(imagePath.isEmpty() ? "No picture selected" : new File(imagePath).getName());
        imageLabel.setBounds(50, 275, 240, 25);
        panel.add(imageLabel);

        JButton uploadButton = Theme.secondaryButton("Upload Picture");
        uploadButton.setBounds(295, 270, 135, 35);
        panel.add(uploadButton);
        uploadButton.addActionListener(e -> chooseImage());

        privateCheckBox = new JCheckBox("Private Account (Only approved followers can see posts)");
        privateCheckBox.setBackground(Theme.BG_LIGHT);
        privateCheckBox.setSelected(profile.isPrivate());
        privateCheckBox.setBounds(50, 325, 380, 30);
        panel.add(privateCheckBox);

        JButton saveButton = Theme.primaryButton("Save Changes");
        saveButton.setBounds(50, 375, 180, 42);
        panel.add(saveButton);

        JButton cancelButton = Theme.secondaryButton("Cancel");
        cancelButton.setBounds(250, 375, 180, 42);
        panel.add(cancelButton);

        JButton deleteAccountBtn = new JButton("🗑 Delete Account Permanently");
        deleteAccountBtn.setBackground(new Color(211, 47, 47));
        deleteAccountBtn.setForeground(Color.WHITE);
        deleteAccountBtn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        deleteAccountBtn.setFocusPainted(false);
        deleteAccountBtn.setBorderPainted(false);
        deleteAccountBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        deleteAccountBtn.setBounds(50, 445, 380, 42);
        panel.add(deleteAccountBtn);

        saveButton.addActionListener(e -> {
            String fullName = nameField.getText().trim();
            String bio = bioArea.getText().trim();

            if (fullName.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Full Name cannot be empty!");
                return;
            }

            profile.setFullName(fullName);
            profile.setBio(bio);
            profile.setImagePath(imagePath);
            profile.setPrivate(privateCheckBox.isSelected());

            if (profileService.saveProfile(profile)) {
                JOptionPane.showMessageDialog(this, "Profile Updated Successfully!");
                new ProfileFrame(username);
                dispose();
            } else {
                JOptionPane.showMessageDialog(this, "Unable to save profile!");
            }
        });

        cancelButton.addActionListener(e -> {
            new ProfileFrame(username);
            dispose();
        });

        deleteAccountBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Are you sure you want to permanently delete your account (@" + username + ") and all your posts?",
                    "Confirm Account Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);

            if (confirm == JOptionPane.YES_OPTION) {
                PostService postService = new PostService();
                for (Post p : postService.getPostsByUser(username)) {
                    postService.deletePost(p.getId());
                }
                profileService.deleteProfile(username);
                userService.deleteUserAccount(username);

                JOptionPane.showMessageDialog(this, "Your account and data have been permanently deleted.");
                new LoginFrame();
                dispose();
            }
        });

        add(panel);
        setVisible(true);
    }

    private void chooseImage() {
        JFileChooser chooser = new JFileChooser();
        FileNameExtensionFilter filter = new FileNameExtensionFilter("Image Files", "jpg", "jpeg", "png", "gif");
        chooser.setFileFilter(filter);

        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selectedFile = chooser.getSelectedFile();
            imagePath = selectedFile.getAbsolutePath();
            imageLabel.setText(selectedFile.getName());
        }
    }
}