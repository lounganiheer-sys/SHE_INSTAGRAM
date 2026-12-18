package model;

import java.util.List;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;

public interface Post {
    // Render a fresh, proportional copy. Original image files are never changed.
    default BufferedImage renderImage(String path, int maxWidth, int maxHeight) {
        if (path == null || path.isBlank() || maxWidth <= 0 || maxHeight <= 0) {
            return null;
        }
        try {
            BufferedImage original = ImageIO.read(new File(path));
            if (original == null) return null;
            double scale = Math.min(1.0, Math.min(
                    (double) maxWidth / original.getWidth(),
                    (double) maxHeight / original.getHeight()));
            int w = Math.max(1, (int) Math.round(original.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(original.getHeight() * scale));

            BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = result.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(original, 0, 0, w, h, null);
            } finally {
                g.dispose();
            }
            return result;
        } catch (IOException e) {
            return null;
        }
    }

    String getId();
    String getUsername();
    String getCaption();
    String getDisplayDetails();
    List<String> getImagePaths();
    int getLikes();
    void addLike();
    List<String> getComments();
    void addComment(String comment);
    long getTimestamp();
}