package she.she_instagram_web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@Service
class Videos {
    static final int CHUNK = 262_144;
    private static final int LIMIT = 24 * 1024 * 1024;
    private static final Pattern BYTE_RANGE = Pattern.compile("bytes=([0-9]*)-([0-9]*)");
    private final Semaphore encoders = new Semaphore(2);
    private final JdbcTemplate db;
    private final Posts posts;

    Videos(JdbcTemplate db, Posts posts) {
        this.db = db;
        this.posts = posts;
    }

    String create(String owner, String caption, MultipartFile video) {
        if (video.isEmpty() || video.getSize() > LIMIT) throw Checks.bad("Use an MP4 or WebM video up to 24 MB.");
        if (!encoders.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Video processing is busy. Try again shortly.");
        Path input = null;
        Path output = null;
        Path result = null;
        try {
            input = Files.createTempFile("she-video-", ".upload");
            output = Files.createTempFile("she-video-", ".mp4");
            result = Files.createTempFile("she-video-", ".probe");
            video.transferTo(input);
            String format = format(input);
            run(10, result, "ffprobe", "-v", "error", "-protocol_whitelist", "file,pipe", "-f", format,
                    "-select_streams", "v:0", "-show_entries", "format=duration:stream=width,height",
                    "-of", "default=noprint_wrappers=1", input.toString());
            String details = Files.readString(result);
            if (dimension(details, "width") > 4096 || dimension(details, "height") > 4096) {
                throw Checks.bad("Video resolution exceeds the 4096-pixel limit.");
            }
            var duration = Pattern.compile("(?m)^duration=([0-9]+(?:\\.[0-9]+)?)$").matcher(details);
            if (!duration.find() || Double.parseDouble(duration.group(1)) > 90) {
                throw Checks.bad("Choose a video up to 90 seconds long.");
            }
            run(60, null, "ffmpeg", "-v", "error", "-nostdin", "-y", "-protocol_whitelist", "file,pipe",
                    "-threads", "2", "-filter_threads", "2", "-f", format, "-i", input.toString(), "-map", "0:v:0", "-map", "0:a:0?",
                    "-map_metadata", "-1", "-vf", "scale=w='min(960,iw)':h='min(540,ih)':force_original_aspect_ratio=decrease:force_divisible_by=2",
                    "-c:v", "libx264", "-threads", "2", "-preset", "veryfast", "-crf", "25", "-maxrate", "1700k",
                    "-bufsize", "3400k", "-r", "30", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "96k",
                    "-movflags", "+faststart", "-fs", Integer.toString(LIMIT), output.toString());
            long size = Files.size(output);
            if (size == 0 || size >= LIMIT) throw Checks.bad("The encoded video exceeds the upload limit.");
            return posts.createVideo(owner, caption, Files.readAllBytes(output));
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().contains("Cannot run program")) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Install FFmpeg and FFprobe to upload video.");
            }
            throw Checks.bad("The video could not be read.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Video processing was interrupted.");
        } finally {
            delete(input);
            delete(output);
            delete(result);
            encoders.release();
        }
    }

    ResponseEntity<StreamingResponseBody> stream(String viewer, String id, String range) {
        posts.visible(viewer, id);
        int size = db.query("SELECT byte_length FROM web_videos WHERE post_id=?", (rs, row) -> rs.getInt(1), id)
                .stream().findFirst().orElseThrow(Checks::missing);
        int[] offsets = range(range, size);
        if (offsets == null) {
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes").header(HttpHeaders.CONTENT_RANGE, "bytes */" + size).build();
        }
        int from = offsets[0];
        int to = offsets[1];
        StreamingResponseBody body = response -> {
            int last = to / CHUNK;
            for (int batch = from / CHUNK; batch <= last; batch += 8) {
                int endBatch = Math.min(last, batch + 7);
                var chunks = db.query("""
                    SELECT payload FROM web_video_chunks WHERE post_id=? AND position BETWEEN ? AND ? ORDER BY position
                    """, (rs, row) -> rs.getBytes(1), id, batch, endBatch);
                if (chunks.size() != endBatch - batch + 1) throw new IOException("The video changed during playback");
                for (int index = 0; index < chunks.size(); index++) {
                    byte[] bytes = chunks.get(index);
                    int chunk = batch + index;
                    int first = chunk == from / CHUNK ? from % CHUNK : 0;
                    int end = chunk == last ? to % CHUNK + 1 : bytes.length;
                    response.write(bytes, first, end - first);
                }
            }
        };
        var response = ResponseEntity.status(range == null ? 200 : 206).contentType(MediaType.parseMediaType("video/mp4"))
                .header(HttpHeaders.ACCEPT_RANGES, "bytes").contentLength(to-from+1L);
        if (range != null) response.header(HttpHeaders.CONTENT_RANGE, "bytes " + from + "-" + to + "/" + size);
        return response.body(body);
    }

    static int[] range(String range, int size) {
        if (range == null) return new int[]{0,size-1};
        Matcher m = BYTE_RANGE.matcher(range);
        if (!m.matches()) return null;
        try {
            if (m.group(1).isEmpty()) {
                int length = Integer.parseInt(m.group(2));
                return length > 0 ? new int[]{Math.max(0,size-length),size-1} : null;
            }
            int start = Integer.parseInt(m.group(1));
            int end = m.group(2).isEmpty() ? size-1 : Math.min(Integer.parseInt(m.group(2)),size-1);
            return start < size && end >= start ? new int[]{start,end} : null;
        } catch (NumberFormatException ignore) {
            return null;
        }
    }

    private static int dimension(String details, String axis) {
        Matcher match = Pattern.compile("(?m)^" + axis + "=([0-9]{1,5})$").matcher(details);
        if (!match.find()) throw Checks.bad("The upload must contain a video stream.");
        return Integer.parseInt(match.group(1));
    }

    private static String format(Path input) throws IOException {
        try (var stream = Files.newInputStream(input)) {
            byte[] prefix = stream.readNBytes(12);
            if (prefix.length == 12 && prefix[4] == 'f' && prefix[5] == 't' && prefix[6] == 'y' && prefix[7] == 'p') {
                return "mov";
            }
            if (prefix.length >= 4 && prefix[0] == 0x1a && prefix[1] == 0x45
                    && prefix[2] == (byte) 0xdf && prefix[3] == (byte) 0xa3) return "matroska";
        }
        throw Checks.bad("Only MP4 and WebM videos are supported.");
    }

    private static void run(int seconds, Path result, String... command) throws IOException, InterruptedException {
        var process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(result == null ? ProcessBuilder.Redirect.DISCARD : ProcessBuilder.Redirect.to(result.toFile())).start();
        try {
            if (!process.waitFor(seconds, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw Checks.bad("The video could not be processed in time or its format is invalid.");
            }
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static void delete(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // Temporary files are kept outside the application and database.
            }
        }
    }
}
