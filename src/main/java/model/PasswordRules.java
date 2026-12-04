package model;

/**
 * Password rules for new accounts. Existing accounts are not checked, so
 * older and test accounts with shorter passwords can still log in.
 * @author nate sheffield
 */
public final class PasswordRules {
    /** Fewest characters a new password may have. */
    public static final int MIN_LENGTH = 7;

    /** Message shown when a new password does not meet the rules. */
    public static final String MESSAGE =
            "Password must be at least 7 characters and have 1 special character as well as 1 capital letter.";

    /**
     * Not used; this class only holds static helpers.
     */
    private PasswordRules() { }

    /**
     * Checks a new password: at least 7 characters, 1 capital letter and
     * 1 special character (anything that is not a letter, digit or space).
     * @param password the password the user typed
     * @return true when the password meets every rule
     */
    public static boolean isValid(String password) {
        if (password == null || password.length() < MIN_LENGTH) return false;
        boolean capital = false;
        boolean special = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isUpperCase(c)) capital = true;
            else if (!Character.isLetterOrDigit(c) && !Character.isWhitespace(c)) special = true;
        }
        return capital && special;
    }
}
