package model;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Stores salted password hashes and supports older local user files during migration. */
final class PasswordHash {
    private static final String PREFIX = "pbkdf2-sha256$";
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHash() { }

    static String encode(String password) {
        if (password == null) return null;
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return PREFIX + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(derive(password, salt));
    }

    static String upgrade(String saved) {
        return saved != null && saved.startsWith(PREFIX) ? saved : encode(saved);
    }

    static boolean matches(String saved, String supplied) {
        if (saved == null || supplied == null) return false;
        if (!saved.startsWith(PREFIX)) {
            return MessageDigest.isEqual(saved.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
        }
        String[] fields = saved.substring(PREFIX.length()).split("\\$", -1);
        if (fields.length != 2) return false;
        try {
            byte[] salt = Base64.getDecoder().decode(fields[0]);
            byte[] expected = Base64.getDecoder().decode(fields[1]);
            return salt.length == 16 && expected.length == 32
                    && MessageDigest.isEqual(expected, derive(supplied, salt));
        } catch (IllegalArgumentException invalidEncoding) {
            return false;
        }
    }

    private static byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Password hashing unavailable.", failure);
        } finally {
            spec.clearPassword();
        }
    }
}
