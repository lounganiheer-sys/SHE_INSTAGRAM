package model;

import java.awt.image.BufferedImage;

public class SepiaFilter extends PostDecorator {
    public SepiaFilter(Post wrappedPost) {
        super(wrappedPost);
    }

    @Override
    public String getDisplayDetails() {
        return wrappedPost.getDisplayDetails() + " [Filter: Sepia]";
    }

    @Override
    public BufferedImage renderImage(String path, int maxWidth, int maxHeight) {
        BufferedImage image = super.renderImage(path, maxWidth, maxHeight);
        if (image == null) return null;

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int a = (argb >>> 24) & 255;
                int r = (argb >>> 16) & 255;
                int g = (argb >>> 8) & 255;
                int b = argb & 255;
                int sr = Math.min(255, (int) (0.393*r + 0.769*g + 0.189*b));
                int sg = Math.min(255, (int) (0.349*r + 0.686*g + 0.168*b));
                int sb = Math.min(255, (int) (0.272*r + 0.534*g + 0.131*b));
                image.setRGB(x, y, (a << 24) | (sr << 16) | (sg << 8) | sb);
            }
        }
        return image;
    }
}
