package model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class UserProfile {

    private String username;
    private String fullName;
    private String bio;
    private String imagePath;
    private boolean isPrivate;

    private List<String> followers;
    private List<String> following;
    private List<String> pendingRequests;
    private List<String> blockedUsers;

    public UserProfile(String username, String fullName, String bio, String imagePath) {
        this.username = username;
        this.fullName = fullName;
        this.bio = bio;
        this.imagePath = imagePath;
        this.isPrivate = false;
        this.followers = new ArrayList<>();
        this.following = new ArrayList<>();
        this.pendingRequests = new ArrayList<>();
        this.blockedUsers = new ArrayList<>();
    }

    public String getUsername() { return username; }
    public String getFullName() { return fullName; }
    public String getBio() { return bio; }
    public String getImagePath() { return imagePath; }
    public boolean isPrivate() { return isPrivate; }

    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setBio(String bio) { this.bio = bio; }
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }
    public void setPrivate(boolean isPrivate) { this.isPrivate = isPrivate; }

    // Encapsulated Lists (Unmodifiable getters + controlled methods)
    public List<String> getFollowers() { return Collections.unmodifiableList(followers); }
    public List<String> getFollowing() { return Collections.unmodifiableList(following); }
    public List<String> getPendingRequests() { return Collections.unmodifiableList(pendingRequests); }
    public List<String> getBlockedUsers() { return Collections.unmodifiableList(blockedUsers); }

    public void addFollower(String user) {
        if (!followers.contains(user)) followers.add(user);
    }

    public void removeFollower(String user) {
        followers.remove(user);
    }

    public void addFollowing(String user) {
        if (!following.contains(user)) following.add(user);
    }

    public void removeFollowing(String user) {
        following.remove(user);
    }

    public void addPendingRequest(String user) {
        if (!pendingRequests.contains(user) && !followers.contains(user)) {
            pendingRequests.add(user);
        }
    }

    public void approveRequest(String user) {
        if (pendingRequests.remove(user)) {
            addFollower(user);
        }
    }

    public void rejectRequest(String user) {
        pendingRequests.remove(user);
    }

    public void blockUser(String user) {
        if (!blockedUsers.contains(user)) {
            blockedUsers.add(user);
            removeFollower(user);
            removeFollowing(user);
            pendingRequests.remove(user);
        }
    }

    public void unblockUser(String user) {
        blockedUsers.remove(user);
    }

    public boolean isBlocked(String user) {
        return blockedUsers.contains(user);
    }

    public boolean isFollower(String user) {
        return followers.contains(user);
    }
}