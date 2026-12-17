package gui;

import model.CarouselPost;
import model.PhotoPost;
import model.Post;
import service.PostService;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CreatePostFrame extends JFrame {

    private List<String> selectedImagePaths = new ArrayList<>();
    private JLabel filesLabel;
    private JTextArea captionArea;
    private JCheckBox sepiaCheckBox;
    private JComboBox<String> stickerCombo;

    public CreatePostFrame(String username) {
        setTitle("She Instagram — Create Post");
        setSize(520, 520);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(null);
        panel.setBackground(Theme.BG_LIGHT);

        JLabel heading = new JLabel("✨ Create New Post", SwingConstants.CENTER);
        heading.setFont(Theme.TITLE_FONT);
        heading.setForeground(Theme.PRIMARY_PINK);
        heading.setBounds(100, 15, 320, 40);
        panel.add(heading);

        JButton selectPhotosBtn = Theme.secondaryButton("Select Photo(s) (1 for Photo, 2+ for Carousel)");
        selectPhotosBtn.setBounds(50, 70, 400, 35);
        panel.add(selectPhotosBtn);

        filesLabel = new JLabel("No photos selected");
        filesLabel.setFont(Theme.BODY_FONT);
        filesLabel.setBounds(50, 110, 400, 25);
        panel.add(filesLabel);

        selectPhotosBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setMultiSelectionEnabled(true);
            chooser.setFileFilter(new FileNameExtensionFilter("Images", "jpg", "jpeg", "png", "gif"));
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                selectedImagePaths.clear();
                File[] files = chooser.getSelectedFiles();
                List<String> names = new ArrayList<>();
                for (File f : files) {
                    selectedImagePaths.add(f.getAbsolutePath());
                    names.add(f.getName());
                }
                filesLabel.setText("Selected (" + files.length + "): " + String.join(", ", names));
            }
        });

        JLabel captionLabel = new JLabel("Caption (Optional):");
        captionLabel.setFont(Theme.SUBTITLE_FONT);
        captionLabel.setBounds(50, 150, 250, 25);
        panel.add(captionLabel);

        captionArea = new JTextArea();
        captionArea.setLineWrap(true);
        captionArea.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(captionArea);
        scroll.setBounds(50, 180, 400, 80);
        panel.add(scroll);

        JLabel decoratorHeading = new JLabel("Decorators (Filters & Stickers):");
        decoratorHeading.setFont(Theme.SUBTITLE_FONT);
        decoratorHeading.setForeground(Theme.SECONDARY_PURPLE);
        decoratorHeading.setBounds(50, 275, 300, 25);
        panel.add(decoratorHeading);

        sepiaCheckBox = new JCheckBox("Apply Sepia Filter");
        sepiaCheckBox.setBackground(Theme.BG_LIGHT);
        sepiaCheckBox.setBounds(50, 305, 180, 30);
        panel.add(sepiaCheckBox);

        JLabel stickerLbl = new JLabel("Sticker:");
        stickerLbl.setBounds(240, 305, 60, 30);
        panel.add(stickerLbl);

        String[] stickers = {"None", "Girl Power", "Sparkles", "Queen", "Heart"};
        stickerCombo = new JComboBox<>(stickers);
        stickerCombo.setBounds(300, 305, 150, 30);
        panel.add(stickerCombo);

        JButton postBtn = Theme.primaryButton("Share Post");
        postBtn.setBounds(50, 375, 190, 42);
        panel.add(postBtn);

        JButton backBtn = Theme.secondaryButton("Cancel");
        backBtn.setBounds(260, 375, 190, 42);
        panel.add(backBtn);

        postBtn.addActionListener(e -> {
            String caption = captionArea.getText().trim();
            if (selectedImagePaths.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please select at least 1 photo!");
                return;
            }
            // Caption is optional now!

            String id = UUID.randomUUID().toString().substring(0, 8);
            long now = System.currentTimeMillis();
            Post basePost;

            if (selectedImagePaths.size() > 1) {
                basePost = new CarouselPost(id, username, caption, selectedImagePaths, now);
            } else {
                basePost = new PhotoPost(id, username, caption, selectedImagePaths.get(0), now);
            }

            boolean useSepia = sepiaCheckBox.isSelected();
            String sticker = (String) stickerCombo.getSelectedItem();

            new PostService().createPost(basePost, useSepia, sticker);

            JOptionPane.showMessageDialog(this, "Post shared successfully!");
            new HomeFrame(username);
            dispose();
        });

        backBtn.addActionListener(e -> {
            new HomeFrame(username);
            dispose();
        });

        add(panel);
        setVisible(true);
    }
}