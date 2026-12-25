package edu.hebeu.campus.infra;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesGcmCryptoTest {

    @Test
    void encryptAndDecryptRoundTrip() {
        AesGcmCrypto crypto = new AesGcmCrypto("unit-test-secret");

        String cipher1 = crypto.encrypt("{\"cookies\":{\"JSESSIONID\":\"abc\"}}");
        String cipher2 = crypto.encrypt("{\"cookies\":{\"JSESSIONID\":\"abc\"}}");

        assertNotEquals(cipher1, cipher2, "相同明文每次加密应使用不同随机 IV");
        assertFalse(cipher1.contains("JSESSIONID"));
        assertEquals("{\"cookies\":{\"JSESSIONID\":\"abc\"}}", crypto.decrypt(cipher1));
        assertEquals("{\"cookies\":{\"JSESSIONID\":\"abc\"}}", crypto.decrypt(cipher2));
    }

    @Test
    void decryptWithDifferentKeyFails() {
        AesGcmCrypto crypto1 = new AesGcmCrypto("key-one");
        AesGcmCrypto crypto2 = new AesGcmCrypto("key-two");
        String cipher = crypto1.encrypt("secret");

        assertThrows(IllegalStateException.class, () -> crypto2.decrypt(cipher));
    }

    @Test
    void tamperedCiphertextFails() {
        AesGcmCrypto crypto = new AesGcmCrypto("key");
        String cipher = crypto.encrypt("secret");
        char last = cipher.charAt(cipher.length() - 1);
        String tampered = cipher.substring(0, cipher.length() - 1) + (last == 'A' ? 'B' : 'A');

        assertThrows(IllegalStateException.class, () -> crypto.decrypt(tampered));
    }

    @Test
    void blankKeyRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AesGcmCrypto(" "));
    }
}
