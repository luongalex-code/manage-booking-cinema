package com.example.project_final_cinema.ui.auth;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public final class AuthInputValidatorTest {
    @Test public void acceptsMatchingDifferentNewPassword() {
        assertNull(AuthInputValidator.validatePasswordChange("oldPassword", "newPassword", "newPassword"));
    }

    @Test public void requiresCurrentPassword() {
        assertNotNull(AuthInputValidator.validatePasswordChange("", "newPassword", "newPassword"));
    }

    @Test public void rejectsShortUnchangedAndMismatchedPasswords() {
        assertNotNull(AuthInputValidator.validatePasswordChange("oldPassword", "short", "short"));
        assertNotNull(AuthInputValidator.validatePasswordChange("oldPassword", "oldPassword", "oldPassword"));
        assertNotNull(AuthInputValidator.validatePasswordChange("oldPassword", "newPassword", "otherPassword"));
    }

    @Test public void rejectsMoreThan72Utf8BytesBeforeSending() {
        String password = new String(new char[37]).replace('\0', 'é');
        assertNotNull(AuthInputValidator.validatePasswordChange("oldPassword", password, password));
    }
}
