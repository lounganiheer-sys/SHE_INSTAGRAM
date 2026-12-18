package model;

import java.util.List;

public abstract class PostDecorator implements Post {
    protected Post wrappedPost;

    public PostDecorator(Post wrappedPost) {
        this.wrappedPost = wrappedPost;
    }

    @Override
    public java.awt.image.BufferedImage renderImage(String path, int maxWidth, int maxHeight) {
        return wrappedPost.renderImage(path, maxWidth, maxHeight);
    }

    @Override public String getId() { return wrappedPost.getId(); }
    @Override public String getUsername() { return wrappedPost.getUsername(); }
    @Override public String getCaption() { return wrappedPost.getCaption(); }
    @Override public String getDisplayDetails() { return wrappedPost.getDisplayDetails(); }
    @Override public List<String> getImagePaths() { return wrappedPost.getImagePaths(); }
    @Override public int getLikes() { return wrappedPost.getLikes(); }
    @Override public void addLike() { wrappedPost.addLike(); }
    @Override public List<String> getComments() { return wrappedPost.getComments(); }
    @Override public void addComment(String comment) { wrappedPost.addComment(comment); }
    @Override public long getTimestamp() { return wrappedPost.getTimestamp(); }
}