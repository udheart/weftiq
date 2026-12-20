package com.weftiq.core.channel;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 开放 Webhook 渠道 HMAC-SHA256 双向签名与常量时间验签工具。
 */
public final class WebhookSignatureSupport {

    public static final String SIGNATURE_HEADER = "X-Weftiq-Signature";
    private static final String PREFIX = "sha256=";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private WebhookSignatureSupport() {
    }

    public static String sign(String secret, byte[] payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(payload);
            return PREFIX + toHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("计算 Webhook HMAC 签名失败", ex);
        }
    }

    public static boolean verify(String secret, byte[] payload, String headerValue) {
        if (secret == null || secret.isBlank() || headerValue == null || !headerValue.startsWith(PREFIX)) {
            return false;
        }
        String expected = sign(secret, payload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                headerValue.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String toHex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        final char[] hex = "0123456789abcdef".toCharArray();
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            chars[i * 2] = hex[v >>> 4];
            chars[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(chars);
    }
}
