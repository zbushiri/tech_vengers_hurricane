package com.model;

import static org.junit.Assert.*;

import model.PasswordRules;
import org.junit.Test;

/**
 * Tests the password rules for new accounts.
 * @author nate sheffield
 */
public class PasswordRulesTest {
    /** A password with 7+ characters, a capital letter and a special character passes. */
    @Test public void strongPasswordPasses() { assertTrue(PasswordRules.isValid("Gamecock!")); }

    /** Exactly 7 characters is long enough. */
    @Test public void sevenCharactersIsEnough() { assertTrue(PasswordRules.isValid("Abcde1#")); }

    /** Six characters is too short even with a capital and special character. */
    @Test public void sixCharactersFails() { assertFalse(PasswordRules.isValid("Abcd1#")); }

    /** A password without a capital letter fails. */
    @Test public void missingCapitalFails() { assertFalse(PasswordRules.isValid("gamecock!")); }

    /** A password without a special character fails. */
    @Test public void missingSpecialFails() { assertFalse(PasswordRules.isValid("Gamecock2026")); }

    /** A space does not count as the special character. */
    @Test public void spaceIsNotSpecial() { assertFalse(PasswordRules.isValid("Game cock")); }

    /** Old-style test passwords like rosa2026 do not meet the new rules. */
    @Test public void oldTestPasswordFails() { assertFalse(PasswordRules.isValid("rosa2026")); }

    /** A missing password fails. */
    @Test public void nullFails() { assertFalse(PasswordRules.isValid(null)); }
}
