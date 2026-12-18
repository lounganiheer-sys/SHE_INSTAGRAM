package model;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

public class StickerDecorator extends PostDecorator {
    private String stickerName;

    public StickerDecorator(Post wrappedPost, String stickerName) {
        super(wrappedPost);
        this.stickerName = stickerName;
    }

    @Override
    public String getDisplayDetails() {
        return wrappedPost.getDisplayDetails() + " [Sticker: " + stickerName + "]";
    }

    @Override
    public BufferedImage renderImage(String path, int maxWidth, int maxHeight) {
        BufferedImage image = super.renderImage(path, maxWidth, maxHeight);
        if (image == null || stickerName == null || stickerName.equals("None")) {
            return image;
        }

        double side = Math.min(110, Math.min(image.getWidth(), image.getHeight()) * 0.29);
        double margin = Math.max(1, side * 0.12);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.translate(image.getWidth() - side - margin, margin);
            g.scale(side / 100.0, side / 100.0);
            g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            switch (stickerName) {
                case "Heart" -> {
                    Path2D heart = new Path2D.Double();
                    heart.moveTo(50, 92);
                    heart.curveTo(37, 81, 5, 59, 5, 34);
                    heart.curveTo(5, 6, 35, 2, 50, 23);
                    heart.curveTo(65, 2, 95, 6, 95, 34);
                    heart.curveTo(95, 59, 63, 81, 50, 92);
                    heart.closePath();
                    g.setColor(new Color(234, 43, 113));
                    g.fill(heart);
                    g.setColor(Color.WHITE);
                    g.draw(heart);
                }
                case "Sparkles" -> {
                    drawSparkle(g, 42, 45, 37);
                    drawSparkle(g, 80, 20, 16);
                    drawSparkle(g, 79, 76, 17);
                }
                case "Queen" -> {
                    Polygon crown = new Polygon(
                            new int[]{6, 26, 50, 74, 94, 81, 19},
                            new int[]{22, 38, 8, 38, 22, 78, 78}, 7);
                    g.setColor(new Color(255, 206, 73));
                    g.fill(crown);
                    g.setColor(Color.WHITE);
                    g.draw(crown);
                    g.setColor(new Color(222, 105, 157));
                    g.fillOval(44, 48, 12, 12);
                    g.setColor(new Color(255, 206, 73));
                    g.fillRoundRect(18, 78, 64, 12, 5, 5);
                    g.setColor(Color.WHITE);
                    g.drawRoundRect(18, 78, 64, 12, 5, 5);
                }
                case "Girl Power" -> {
                    g.setColor(new Color(132, 54, 175));
                    g.fillRoundRect(3, 9, 94, 82, 25, 25);
                    g.setColor(Color.WHITE);
                    g.drawRoundRect(3, 9, 94, 82, 25, 25);
                    g.setFont(new Font("SansSerif", Font.BOLD, 23));
                    drawCentered(g, "GIRL", 42);
                    drawCentered(g, "POWER", 69);
                }
                default -> { /* Unknown stickers receive no overlay. */ }
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private void drawCentered(Graphics2D g, String text, int baseline) {
        g.drawString(text, (100 - g.getFontMetrics().stringWidth(text)) / 2, baseline);
    }

    private void drawSparkle(Graphics2D g, int x, int y, int r) {
        Path2D star = new Path2D.Double();
        star.moveTo(x, y-r);
        star.lineTo(x+r*0.23, y-r*0.23);
        star.lineTo(x+r, y);
        star.lineTo(x+r*0.23, y+r*0.23);
        star.lineTo(x, y+r);
        star.lineTo(x-r*0.23, y+r*0.23);
        star.lineTo(x-r, y);
        star.lineTo(x-r*0.23, y-r*0.23);
        star.closePath();
        g.setColor(new Color(255, 209, 67));
        g.fill(star);
        g.setColor(Color.WHITE);
        g.draw(star);
    }
}
