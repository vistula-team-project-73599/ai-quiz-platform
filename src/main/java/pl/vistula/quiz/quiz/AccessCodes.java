package pl.vistula.quiz.quiz;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Short codes that students type to open a quiz, e.g. "K7M2QX".
 * The alphabet leaves out characters that are easy to confuse when read aloud or copied: 0/O and 1/I.
 */
public final class AccessCodes {

    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // 32 characters
    public static final int LENGTH = 6;                                          // 32^6 ≈ 1 billion codes

    private static final SecureRandom RANDOM = new SecureRandom();

    private AccessCodes() {
    }

    public static String newCode() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /** " k7m2qx " -> "K7M2QX", so students can type the code in any case. */
    public static String normalise(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }
}
