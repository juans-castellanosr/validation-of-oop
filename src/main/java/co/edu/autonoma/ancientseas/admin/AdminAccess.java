package co.edu.autonoma.ancientseas.admin;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Protects the administration mode with a numeric PIN. Only a salted PBKDF2-HMAC-SHA256 hash is stored,
 * and it is compared in constant time. The protection for {@link #DEFAULT_PIN} derives its hash the first
 * time it is needed, so starting the application costs nothing. Instances are thread-safe and never keep a
 * PIN array; the caller owns, and should wipe, the arrays it passes in.
 */
public final class AdminAccess {

    public static final String DEFAULT_PIN = "1234";
    public static final int MIN_DIGITS = 4;
    public static final int MAX_DIGITS = 12;

    private static final String SCHEME = "pbkdf2-sha256";
    private static final String HMAC = "HmacSHA256";
    private static final long SLICE_NANOS = 25_000_000L;
    private static final int ITERATIONS = 600_000;
    private static final String ITERATIONS_PROPERTY = "ancientseas.pinIterations";
    private static final int MAX_ITERATIONS = 2_000_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final int iterations;
    private final byte[] salt;
    private byte[] hash;

    private AdminAccess(int iterations, byte[] salt, byte[] hash) {
        this.iterations = iterations;
        this.salt = salt;
        this.hash = hash;
    }

    /**
     * Creates the protection for a new PIN, with a fresh random salt. The hash uses the 600 000 PBKDF2
     * iterations recommended by OWASP, unless the system property {@code ancientseas.pinIterations} gives
     * another valid count; the browser edition lowers it because PBKDF2 there runs far slower and its PIN only
     * keeps visitors out of the editor of that browser's own copy of the data.
     *
     * @param pin the digits chosen by staff
     * @return the protection that accepts exactly that PIN
     * @throws IllegalArgumentException if the PIN is {@code null} or not {@value #MIN_DIGITS} to
     *                                  {@value #MAX_DIGITS} digits
     */
    public static AdminAccess fromPin(char[] pin) {
        if (!isWellFormed(pin)) {
            throw new IllegalArgumentException(
                    "El PIN debe tener de " + MIN_DIGITS + " a " + MAX_DIGITS + " dígitos, solo números.");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        int iterations = newHashIterations();
        return new AdminAccess(iterations, salt, derive(pin, salt, iterations));
    }

    private static int newHashIterations() {
        int configured = Integer.getInteger(ITERATIONS_PROPERTY, ITERATIONS);
        return configured >= 1 && configured <= MAX_ITERATIONS ? configured : ITERATIONS;
    }

    /**
     * Creates the protection used when nothing was stored yet. Its hash is derived on the first
     * {@link #verify} or {@link #encode}, not here.
     *
     * @return protection for {@link #DEFAULT_PIN}
     */
    public static AdminAccess withDefaultPin() {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return new AdminAccess(newHashIterations(), salt, null);
    }

    /**
     * Rebuilds the protection from its {@linkplain #encode() stored form}.
     *
     * @param encoded text produced by {@link #encode()}
     * @return the equivalent protection
     * @throws IllegalArgumentException if the text is {@code null} or malformed
     */
    public static AdminAccess parse(String encoded) {
        if (encoded == null) {
            throw new IllegalArgumentException("Stored PIN is missing");
        }
        String[] parts = encoded.strip().split("\\$", -1);
        if (parts.length != 4 || !SCHEME.equals(parts[0])) {
            throw new IllegalArgumentException("Stored PIN has an unknown format");
        }
        int storedIterations;
        try {
            storedIterations = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Stored PIN has an unreadable iteration count", e);
        }
        if (storedIterations < 1 || storedIterations > MAX_ITERATIONS) {
            throw new IllegalArgumentException("Stored PIN has an unreasonable iteration count");
        }
        byte[] storedSalt = Base64.getDecoder().decode(parts[2]);
        byte[] storedHash = Base64.getDecoder().decode(parts[3]);
        if (storedSalt.length != SALT_BYTES || storedHash.length != HASH_BYTES) {
            throw new IllegalArgumentException("Stored PIN has the wrong salt or hash length");
        }
        return new AdminAccess(storedIterations, storedSalt, storedHash);
    }

    /**
     * Checks a PIN typed by someone.
     *
     * @param pin the digits typed; not retained and not modified
     * @return {@code true} only if it is the right PIN; malformed input is simply wrong
     */
    public boolean verify(char[] pin) {
        if (!isWellFormed(pin)) {
            return false;
        }
        return MessageDigest.isEqual(hash(), derive(pin, salt, iterations));
    }

    /**
     * Tells whether this protection is weaker than the one a new PIN would get now, so it should be
     * replaced by a fresh hash of the same PIN after a successful {@link #verify}.
     *
     * @return {@code true} if the stored iteration count is below the current one
     */
    public boolean needsRehash() {
        return iterations < newHashIterations();
    }

    /**
     * Returns the text to store: scheme, iterations, salt and hash, never the PIN.
     *
     * @return the encoded form accepted by {@link #parse(String)}
     */
    public String encode() {
        Base64.Encoder base64 = Base64.getEncoder();
        return SCHEME + "$" + iterations + "$" + base64.encodeToString(salt) + "$" + base64.encodeToString(hash());
    }

    private synchronized byte[] hash() {
        if (hash == null) {
            hash = derive(DEFAULT_PIN.toCharArray(), salt, iterations);
        }
        return hash;
    }

    private static boolean isWellFormed(char[] pin) {
        if (pin == null || pin.length < MIN_DIGITS || pin.length > MAX_DIGITS) {
            return false;
        }
        for (char c : pin) {
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /**
     * PBKDF2-HMAC-SHA256 (RFC 8018) for a single 32-byte block, byte for byte what the JDK's
     * {@code PBKDF2WithHmacSHA256} produces for a UTF-8 password. It is written out so that it can give way to
     * other threads every few milliseconds: the browser runtime runs all Java threads on one browser thread
     * and does not preempt a busy one, so an uninterrupted derivation froze the interface for seconds.
     */
    private static byte[] derive(char[] pin, byte[] salt, int iterations) {
        ByteBuffer encoded = StandardCharsets.UTF_8.encode(CharBuffer.wrap(pin));
        byte[] password = new byte[encoded.remaining()];
        encoded.get(password);
        if (encoded.hasArray()) {
            Arrays.fill(encoded.array(), (byte) 0);
        }
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(password, HMAC));
            mac.update(salt);
            byte[] block = mac.doFinal(new byte[] {0, 0, 0, 1});
            byte[] result = block.clone();
            long slice = System.nanoTime();
            for (int i = 1; i < iterations; i++) {
                block = mac.doFinal(block);
                for (int j = 0; j < result.length; j++) {
                    result[j] ^= block[j];
                }
                if (System.nanoTime() - slice > SLICE_NANOS) {
                    Thread.yield();
                    slice = System.nanoTime();
                }
            }
            return result;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        } finally {
            Arrays.fill(password, (byte) 0);
        }
    }
}
