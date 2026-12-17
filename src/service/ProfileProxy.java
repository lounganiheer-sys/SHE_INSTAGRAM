package service;

import model.User;
import model.UserProfile;

public class ProfileProxy {

    private ProfileService profileService = new ProfileService();
    private UserService userService = new UserService();

    // Protection Proxy: Checks if viewer is blocked or if private profile is allowed
    public boolean canViewPosts(String viewerUsername, String targetUsername) {
        if (viewerUsername.equalsIgnoreCase(targetUsername)) {
            return true;
        }

        UserProfile targetProfile = getOrCreateProfile(targetUsername);
        if (targetProfile == null) return false;

        if (targetProfile.isBlocked(viewerUsername)) {
            return false;
        }

        if (targetProfile.isPrivate() && !targetProfile.isFollower(viewerUsername)) {
            return false;
        }

        return true;
    }

    public String getAccessDeniedReason(String viewerUsername, String targetUsername) {
        UserProfile targetProfile = getOrCreateProfile(targetUsername);
        if (targetProfile == null) return "User not found.";
        if (targetProfile.isBlocked(viewerUsername)) {
            return "You cannot view this profile.";
        }
        if (targetProfile.isPrivate() && !targetProfile.isFollower(viewerUsername)) {
            return "This Account is Private. Send a follow request to see their posts.";
        }
        return "";
    }

    public UserProfile getProfileDetails(String targetUsername) {
        return getOrCreateProfile(targetUsername);
    }

    private UserProfile getOrCreateProfile(String username) {
        UserProfile profile = profileService.getProfile(username);
        if (profile == null) {
            User user = userService.getUserByUsername(username);
            if (user != null) {
                profile = new UserProfile(username, user.getFullName(), "Welcome to my profile!", "");
            }
        }
        return profile;
    }
}