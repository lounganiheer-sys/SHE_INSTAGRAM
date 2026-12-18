package she.she_instagram_web;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class Checks {
    static String text(String value, int min, int max, String label) {
        String result = value == null ? "" : value.strip();
        if (result.length() < min || result.length() > max) {
            throw bad(label + " must contain " + min + " to " + max + " characters.");
        }
        return result;
    }

    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "This content is unavailable.");
    }

    static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot perform this action.");
    }
}
