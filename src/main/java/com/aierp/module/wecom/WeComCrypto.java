package com.aierp.module.wecom;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * 企业微信回调加解密（官方算法）：
 * - 签名 = sha1(sort(token, timestamp, nonce, encrypt))
 * - AES-256-CBC（PKCS7 块 32），key = Base64(EncodingAESKey + "=")，iv = key[0..16]
 * - 明文 = random(16) + int32(大端, len) + msg + receiveId
 */
public class WeComCrypto {

    private static final int BLOCK_SIZE = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String token;
    private final byte[] aesKey;
    private final String receiveId;

    public WeComCrypto(String token, String encodingAesKey, String receiveId) {
        this.token = token == null ? "" : token;
        this.receiveId = receiveId == null ? "" : receiveId;
        if (encodingAesKey == null || encodingAesKey.length() != 43) {
            throw new IllegalArgumentException("EncodingAESKey 必须为 43 位");
        }
        this.aesKey = Base64.getDecoder().decode(encodingAesKey + "=");
    }

    public String signature(String timestamp, String nonce, String encrypt) {
        String[] arr = {token, timestamp == null ? "" : timestamp, nonce == null ? "" : nonce,
                encrypt == null ? "" : encrypt};
        Arrays.sort(arr);
        return sha1Hex(String.join("", arr));
    }

    public boolean verify(String msgSignature, String timestamp, String nonce, String encrypt) {
        return signature(timestamp, nonce, encrypt).equals(msgSignature);
    }

    public String decrypt(String encrypted) {
        try {
            byte[] decrypted = doCipher(Base64.getDecoder().decode(encrypted), Cipher.DECRYPT_MODE);
            int pad = decrypted[decrypted.length - 1];
            if (pad < 1 || pad > BLOCK_SIZE || pad > decrypted.length) {
                throw new IllegalArgumentException("PKCS7 填充非法");
            }
            for (int i = decrypted.length - pad; i < decrypted.length; i++) {
                if (decrypted[i] != (byte) pad) {
                    throw new IllegalArgumentException("PKCS7 填充不一致");
                }
            }
            int total = decrypted.length - pad;
            byte[] content = Arrays.copyOfRange(decrypted, 0, total);
            ByteBuffer buf = ByteBuffer.wrap(content);
            buf.position(16);
            int msgLen = buf.getInt();
            if (msgLen < 0 || 20 + msgLen > content.length) {
                throw new IllegalArgumentException("消息长度非法");
            }
            String msg = new String(content, 20, msgLen, StandardCharsets.UTF_8);
            String fromId = new String(content, 20 + msgLen, content.length - 20 - msgLen, StandardCharsets.UTF_8);
            if (!receiveId.isEmpty() && !receiveId.equals(fromId)) {
                throw new IllegalArgumentException("receiveId 不匹配: " + fromId);
            }
            return msg;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("企业微信消息解密失败", e);
        }
    }

    public String encrypt(String plain) {
        try {
            byte[] msg = plain.getBytes(StandardCharsets.UTF_8);
            byte[] random = new byte[16];
            RANDOM.nextBytes(random);
            ByteBuffer buf = ByteBuffer.allocate(16 + 4 + msg.length + receiveId.getBytes(StandardCharsets.UTF_8).length);
            buf.put(random);
            buf.putInt(msg.length);
            buf.put(msg);
            buf.put(receiveId.getBytes(StandardCharsets.UTF_8));
            byte[] source = buf.array();
            byte[] padded = pkcs7Pad(source, BLOCK_SIZE);
            return Base64.getEncoder().encodeToString(doCipher(padded, Cipher.ENCRYPT_MODE));
        } catch (Exception e) {
            throw new IllegalStateException("企业微信消息加密失败", e);
        }
    }

    private byte[] doCipher(byte[] data, int mode) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
        SecretKeySpec keySpec = new SecretKeySpec(aesKey, "AES");
        cipher.init(mode, keySpec, new IvParameterSpec(Arrays.copyOfRange(aesKey, 0, 16)));
        return cipher.doFinal(data);
    }

    static byte[] pkcs7Pad(byte[] data, int blockSize) {
        int pad = blockSize - (data.length % blockSize);
        byte[] out = Arrays.copyOf(data, data.length + pad);
        Arrays.fill(out, data.length, out.length, (byte) pad);
        return out;
    }

    private static String sha1Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
