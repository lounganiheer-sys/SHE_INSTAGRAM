package model;

import java.util.ArrayList;
import java.util.List;

public class CarouselPost implements Post {
    private String id;
    private String username;
    private String caption;
    private List<String> imagePaths;
    private int likes;
    private List<String> comments;
    private long timestamp;

    public CarouselPost(String id, String username, String caption, List<String> imagePaths, long timestamp) {
        this.id = id;
        this.username = username;
        this.caption = caption;
        this.imagePaths = new ArrayList<>(imagePaths);
        this.likes = 0;
        this.comments = new ArrayList<>();
        this.timestamp = timestamp;
    }

    @Override public String getId() { return id; }
    @Override public String getUsername() { return username; }
    @Override public String getCaption() { return caption; }
    @Override public String getDisplayDetails() { return "Carousel (" + imagePaths.size() + " photos)"; }
    @Override public List<String> getImagePaths() { return imagePaths; }
    @Override public int getLikes() { return likes; }
    @Override public void addLike() { likes++; }
    @Override public List<String> getComments() { return comments; }
    @Override public void addComment(String comment) { comments.add(comment); }
    @Override public long getTimestamp() { return timestamp; }
}