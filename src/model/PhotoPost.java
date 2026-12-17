package model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PhotoPost implements Post {
    private String id;
    private String username;
    private String caption;
    private String imagePath;
    private int likes;
    private List<String> comments;
    private long timestamp;

    public PhotoPost(String id, String username, String caption, String imagePath, long timestamp) {
        this.id = id;
        this.username = username;
        this.caption = caption;
        this.imagePath = imagePath;
        this.likes = 0;
        this.comments = new ArrayList<>();
        this.timestamp = timestamp;
    }

    @Override public String getId() { return id; }
    @Override public String getUsername() { return username; }
    @Override public String getCaption() { return caption; }
    @Override public String getDisplayDetails() { return "Photo: " + imagePath; }
    @Override public List<String> getImagePaths() { return Collections.singletonList(imagePath); }
    @Override public int getLikes() { return likes; }
    @Override public void addLike() { likes++; }
    @Override public List<String> getComments() { return comments; }
    @Override public void addComment(String comment) { comments.add(comment); }
    @Override public long getTimestamp() { return timestamp; }
}