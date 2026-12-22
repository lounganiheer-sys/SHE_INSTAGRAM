package she.she_instagram_web;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import model.CarouselPost;
import model.PhotoPost;
import model.Post;
import model.SepiaFilter;
import model.StickerDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
class PhotoRenderer {
    private static final Set<String> FORMATS = Set.of("png", "jpeg", "gif");
    private static final Set<String> STICKERS = Set.of("None", "Girl Power", "Sparkles", "Queen", "Heart");

    Post model(String id, String owner, String caption, int count, boolean sepia, String sticker) {
        if (!STICKERS.contains(sticker)) throw Checks.bad("Choose an available sticker.");
        List<String> paths = java.util.stream.IntStream.range(0, count).mapToObj(Integer::toString).toList();
        Post post = count == 1 ? new PhotoPost(id, owner, caption, paths.getFirst(), System.currentTimeMillis())
                : new CarouselPost(id, owner, caption, paths, System.currentTimeMillis());
        if (sepia) post = new SepiaFilter(post);
        return sticker.equals("None") ? post : new StickerDecorator(post, sticker);
    }

    byte[] render(MultipartFile upload, Post post, int size) {
        if (upload.getSize() > 6L * 1024 * 1024) throw Checks.bad("Choose photos up to 6 MB.");
        if (upload.isEmpty()) throw Checks.bad("Choose a photo to upload.");
        Path temp = null;
        try {
            temp = Files.createTempFile("she-photo-", ".upload");
            upload.transferTo(temp);
            validate(temp);
            BufferedImage image = post.renderImage(temp.toString(), size, size);
            if (image == null) throw Checks.bad("That photo could not be read.");
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            ImageIO.write(image, "png", result);
            return result.toByteArray();
        } catch (IOException e) {
            throw Checks.bad("That photo could not be read or saved.");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException e) {
                    org.slf4j.LoggerFactory.getLogger(PhotoRenderer.class).warn("Could not remove a temporary upload", e);
                }
            }
        }
    }

    byte[] thumbnail(byte[] bytes) {
        try {
            var image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            double scale = Math.min(1, 480.0 / Math.max(image.getWidth(), image.getHeight()));
            int width = Math.max(1, (int) (image.getWidth() * scale));
            int height = Math.max(1, (int) (image.getHeight() * scale));
            var reduced = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            var canvas = reduced.createGraphics();
            try {
                canvas.setColor(java.awt.Color.WHITE);
                canvas.fillRect(0, 0, width, height);
                canvas.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                canvas.drawImage(image, 0, 0, width, height, null);
            } finally {
                canvas.dispose();
            }
            var output = new ByteArrayOutputStream();
            ImageIO.write(reduced, "jpg", output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not create the photo preview", e);
        }
    }

    private static void validate(Path file) throws IOException {
        try (var stream = ImageIO.createImageInputStream(file.toFile())) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw Checks.bad("Use a PNG, JPEG, or GIF photo.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw Checks.bad("Use a PNG, JPEG, or GIF photo.");
                }
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 20_000_000) {
                    throw Checks.bad("Choose a photo under 20 megapixels.");
                }
            } finally {
                reader.dispose();
            }
        }
    }
}
