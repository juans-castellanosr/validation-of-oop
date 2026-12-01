package co.edu.autonoma.ancientseas.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.junit.jupiter.api.Test;

class AdminAccessTest {

    @Test
    void acceptsTheRightPinAndRejectsWrongAndMalformedOnes() {
        AdminAccess access = AdminAccess.fromPin("48151623".toCharArray());

        assertTrue(access.verify("48151623".toCharArray()));
        assertFalse(access.verify("48151624".toCharArray()));
        assertFalse(access.verify("4815162".toCharArray()));
        assertFalse(access.verify("".toCharArray()));
        assertFalse(access.verify("4815 1623".toCharArray()));
        assertFalse(access.verify("٤٨١٥١٦٢٣".toCharArray()));
        assertFalse(access.verify(null));
    }

    @Test
    void defaultPinWorks() {
        assertTrue(AdminAccess.withDefaultPin().verify(AdminAccess.DEFAULT_PIN.toCharArray()));
        assertEquals("1234", AdminAccess.DEFAULT_PIN);
    }

    @Test
    void rejectsPinsOutsideFourToTwelveDigits() {
        for (String bad : new String[] {"123", "1234567890123", "12a4", "", "١٢٣٤"}) {
            assertThrows(IllegalArgumentException.class, () -> AdminAccess.fromPin(bad.toCharArray()), bad);
        }
        assertThrows(IllegalArgumentException.class, () -> AdminAccess.fromPin(null));
        AdminAccess.fromPin("1234".toCharArray());
        AdminAccess.fromPin("123456789012".toCharArray());
    }

    @Test
    void encodingRoundTripsAndNeverContainsThePin() {
        AdminAccess access = AdminAccess.fromPin("987654".toCharArray());

        String encoded = access.encode();
        AdminAccess restored = AdminAccess.parse(encoded);

        assertTrue(restored.verify("987654".toCharArray()));
        assertFalse(restored.verify("987655".toCharArray()));
        assertEquals(encoded, restored.encode());
        assertFalse(encoded.contains("987654"));
    }

    @Test
    void newHashesUseTheConfiguredCostAndStoredOnesKeepTheirOwn() {
        AdminAccess desktop = AdminAccess.fromPin("2468".toCharArray());
        System.setProperty("ancientseas.pinIterations", "1000");
        try {
            AdminAccess browser = AdminAccess.fromPin("2468".toCharArray());

            assertTrue(browser.encode().startsWith("pbkdf2-sha256$1000$"));
            assertTrue(browser.verify("2468".toCharArray()));
            assertTrue(desktop.encode().startsWith("pbkdf2-sha256$600000$"));
            assertTrue(desktop.verify("2468".toCharArray()));
        } finally {
            System.clearProperty("ancientseas.pinIterations");
        }
    }

    @Test
    void anInvalidConfiguredCostFallsBackToTheDefault() {
        System.setProperty("ancientseas.pinIterations", "0");
        try {
            assertTrue(AdminAccess.fromPin("2468".toCharArray()).encode().startsWith("pbkdf2-sha256$600000$"));
        } finally {
            System.clearProperty("ancientseas.pinIterations");
        }
    }

    @Test
    void aWeakerStoredHashAsksToBeReplacedButAFreshOneDoesNot() {
        System.setProperty("ancientseas.pinIterations", "120000");
        AdminAccess legacy;
        try {
            legacy = AdminAccess.parse(AdminAccess.fromPin("2468".toCharArray()).encode());
        } finally {
            System.clearProperty("ancientseas.pinIterations");
        }

        assertTrue(legacy.verify("2468".toCharArray()));
        assertTrue(legacy.needsRehash());
        assertFalse(AdminAccess.fromPin("2468".toCharArray()).needsRehash());
        assertFalse(AdminAccess.withDefaultPin().needsRehash());
    }

    @Test
    void theDefaultProtectionEncodesAHashThatStillAcceptsTheDefaultPin() {
        AdminAccess restored = AdminAccess.parse(AdminAccess.withDefaultPin().encode());

        assertTrue(restored.verify(AdminAccess.DEFAULT_PIN.toCharArray()));
        assertFalse(restored.verify("4321".toCharArray()));
    }

    @Test
    void hashesStoredWithTheJdkPbkdf2StillVerify() throws Exception {
        byte[] salt = new byte[16];
        for (int i = 0; i < salt.length; i++) {
            salt[i] = (byte) (i * 37 + 11);
        }
        for (String pin : new String[] {"1234", "5678", "000000000000", "48151623"}) {
            for (int iterations : new int[] {1, 2, 1000, 120_000}) {
                byte[] jdk = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, iterations, 256)).getEncoded();
                Base64.Encoder base64 = Base64.getEncoder();
                AdminAccess stored = AdminAccess.parse("pbkdf2-sha256$" + iterations + "$"
                        + base64.encodeToString(salt) + "$" + base64.encodeToString(jdk));

                assertTrue(stored.verify(pin.toCharArray()), pin + " at " + iterations);
                assertFalse(stored.verify("9999".toCharArray()), pin + " at " + iterations);
            }
        }
    }

    @Test
    void desktopCostHashesFromTheJdkPbkdf2StillVerify() throws Exception {
        byte[] salt = Base64.getDecoder().decode("k38W8bNYykDzE2TJ10H/+g==");
        for (String pin : new String[] {"1234", "905172"}) {
            byte[] jdk = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, 600_000, 256)).getEncoded();
            Base64.Encoder base64 = Base64.getEncoder();
            AdminAccess stored = AdminAccess.parse("pbkdf2-sha256$600000$" + base64.encodeToString(salt) + "$"
                    + base64.encodeToString(jdk));

            assertTrue(stored.verify(pin.toCharArray()), pin);
            assertFalse(stored.verify("12345".toCharArray()), pin);
        }
    }

    @Test
    void sameSecretGetsDifferentSalts() {
        char[] pin = "1234".toCharArray();

        assertNotEquals(AdminAccess.fromPin(pin).encode(), AdminAccess.fromPin(pin).encode());
    }

    @Test
    void parseRejectsMalformedText() {
        String valid = AdminAccess.withDefaultPin().encode();
        String[] parts = valid.split("\\$");
        String shortSalt = Base64.getEncoder().encodeToString(new byte[4]);
        String[] bad = {"", "garbage", "a$b$c", valid + "$extra", "md5$1$" + parts[2] + "$" + parts[3],
            "pbkdf2-sha256$x$" + parts[2] + "$" + parts[3], "pbkdf2-sha256$0$" + parts[2] + "$" + parts[3],
            "pbkdf2-sha256$999999999$" + parts[2] + "$" + parts[3], "pbkdf2-sha256$1$!!!$" + parts[3],
            "pbkdf2-sha256$1$" + shortSalt + "$" + parts[3]};
        for (String text : bad) {
            assertThrows(IllegalArgumentException.class, () -> AdminAccess.parse(text), text);
        }
        assertThrows(IllegalArgumentException.class, () -> AdminAccess.parse(null));
    }
}
