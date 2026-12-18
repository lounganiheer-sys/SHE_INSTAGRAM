package she.she_instagram_web;

import org.junit.jupiter.api.Test;
import service.PasswordUtil;
import service.UserService;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountRulesTests {
    @Test
    void originalCnicRuleChecksLengthAndAnEvenFinalDigit() {
        UserService desktopRules = new UserService();
        assertTrue(desktopRules.isValidFemaleCnic("00000-0000000-2"));
        assertFalse(desktopRules.isValidFemaleCnic("00000-0000000-3"));
        assertFalse(desktopRules.isValidFemaleCnic("00000-000000-2"));
        assertFalse(desktopRules.isValidFemaleCnic(null));
    }

    @Test
    void originalPasswordHashVerifiesOnlyTheMatchingPassword() {
        String hash = PasswordUtil.hashPassword("unit-test-password");
        assertTrue(PasswordUtil.verifyPassword("unit-test-password", hash));
        assertFalse(PasswordUtil.verifyPassword("wrong-password", hash));
    }
}
