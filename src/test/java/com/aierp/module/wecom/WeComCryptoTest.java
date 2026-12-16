package com.aierp.module.wecom;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 企业微信回调加解密纯单测：签名、AES 往返、receiveId 校验、PKCS7(块 32)。
 */
class WeComCryptoTest {

    private static final String KEY43 = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";

    private WeComCrypto crypto(String receiveId) {
        return new WeComCrypto("test-token", KEY43, receiveId);
    }

    @Test
    void roundTripChineseMessage() {
        WeComCrypto c = crypto("corp-1");
        String plain = "你好，ERP 助手：库存 < 安全库存！& 100%";
        String encrypted = c.encrypt(plain);
        assertEquals(plain, c.decrypt(encrypted));
    }

    @Test
    void signatureVerifyAndTamper() {
        WeComCrypto c = crypto("corp-1");
        String enc = c.encrypt("hello");
        String sig = c.signature("1700000000", "nonce123", enc);
        assertEquals(40, sig.length());
        assertTrue(c.verify(sig, "1700000000", "nonce123", enc));
        assertFalse(c.verify("deadbeef", "1700000000", "nonce123", enc));
        assertFalse(c.verify(sig, "1700000001", "nonce123", enc));
    }

    @Test
    void receiveIdMismatchRejected() {
        String encrypted = crypto("corp-1").encrypt("payload");
        assertThrows(IllegalArgumentException.class, () -> crypto("corp-2").decrypt(encrypted));
    }

    @Test
    void invalidEncodingAesKeyRejected() {
        assertThrows(IllegalArgumentException.class, () -> new WeComCrypto("t", "short", "c"));
    }

    @Test
    void pkcs7PadBlock32() {
        assertArrayEquals(pad(0, 32), WeComCrypto.pkcs7Pad(new byte[0], 32));
        assertEquals(32, WeComCrypto.pkcs7Pad(new byte[1], 32).length);
        assertEquals(64, WeComCrypto.pkcs7Pad(new byte[32], 32).length);
        byte[] padded = WeComCrypto.pkcs7Pad(new byte[33], 32);
        assertEquals(64, padded.length);
        assertEquals(31, padded[63]);
    }

    @Test
    void encryptIsRandomizedButDecryptStable() {
        WeComCrypto c = crypto("corp-1");
        String e1 = c.encrypt("same-content");
        String e2 = c.encrypt("same-content");
        assertNotEquals(e1, e2);
        assertEquals("same-content", c.decrypt(e1));
        assertEquals("same-content", c.decrypt(e2));
    }

    private static byte[] pad(int dataLen, int padLen) {
        byte[] out = new byte[dataLen + padLen];
        java.util.Arrays.fill(out, dataLen, out.length, (byte) padLen);
        return out;
    }
}
