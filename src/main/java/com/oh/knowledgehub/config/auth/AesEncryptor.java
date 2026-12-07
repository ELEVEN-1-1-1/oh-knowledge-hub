package com.oh.knowledgehub.config.auth;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class AesEncryptor {

    private static final String ALGORITHM = "AES/ECB/PKCS5Padding";
    // 32 字节 = 256 位，满足 AES-256 要求
    private static final String FALLBACK_KEY = "oh-knowledge-hub-aes-key-2026-32bytes!!";

    private static String getKey() {
        String env = System.getenv("LLM_CONFIG_KEY");
        return (env != null && !env.isEmpty()) ? env : FALLBACK_KEY;
    }

    public static String encrypt(String plainText) {
        try {
            // 取前 32 字节
            byte[] keyBytes = new byte[32];
            byte[] src = getKey().getBytes(StandardCharsets.UTF_8);
            System.arraycopy(src, 0, keyBytes, 0, Math.min(src.length, 32));

            SecretKeySpec key = new SecretKeySpec(keyBytes, "AES");
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception e) {
            throw new RuntimeException("AES encrypt failed", e);
        }
    }

    public static String decrypt(String encryptedText) {
        try {
            byte[] keyBytes = new byte[32];
            byte[] src = getKey().getBytes(StandardCharsets.UTF_8);
            System.arraycopy(src, 0, keyBytes, 0, Math.min(src.length, 32));

            SecretKeySpec key = new SecretKeySpec(keyBytes, "AES");
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key);
            byte[] decrypted = cipher.doFinal(Base64.getDecoder().decode(encryptedText));
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("AES decrypt failed", e);
        }
    }
}
