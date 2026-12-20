package com.weftiq.core.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weftiq.core.config.WeftiqProperties;
import com.weftiq.spi.auth.AuthTokenService;
import com.weftiq.spi.auth.AuthenticatedAgent;
import com.weftiq.spi.auth.IssuedToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于纯 JDK HmacSHA256 的标准 JWT 令牌签发与验签默认实现。
 */
public class HmacJwtTokenService implements AuthTokenService {

    private static final Logger log = LoggerFactory.getLogger(HmacJwtTokenService.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final String HEADER_B64 = URL_ENCODER.encodeToString(
            "{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8)
    );

    private final byte[] signingKey;
    private final long ttlSeconds;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public HmacJwtTokenService(WeftiqProperties properties, ObjectMapper objectMapper) {
        this(
                properties.getAuth() != null ? properties.getAuth().getJwtSecret() : "",
                properties.getAuth() != null ? properties.getAuth().getTokenTtlHours() : 24L,
                objectMapper,
                Clock.systemUTC()
        );
    }

    public HmacJwtTokenService(String rawSecret, long ttlHours, ObjectMapper objectMapper, Clock clock) {
        this.signingKey = resolveSigningKey(rawSecret);
        this.ttlSeconds = Math.max(1L, ttlHours) * 3600L;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public IssuedToken issueToken(Long agentId, String username, String role) {
        Instant now = clock.instant();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", String.valueOf(agentId));
        payload.put("usr", username);
        payload.put("role", role);
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        try {
            String payloadB64 = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = HEADER_B64 + "." + payloadB64;
            String signatureB64 = URL_ENCODER.encodeToString(sign(signingInput));
            return new IssuedToken(signingInput + "." + signatureB64, expiresAt);
        } catch (Exception ex) {
            throw new IllegalStateException("签发认证令牌失败", ex);
        }
    }

    @Override
    public Optional<AuthenticatedAgent> parseToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            byte[] providedSig = URL_DECODER.decode(parts[2]);
            byte[] expectedSig = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(providedSig, expectedSig)) {
                return Optional.empty();
            }

            JsonNode header = objectMapper.readTree(URL_DECODER.decode(parts[0]));
            if (!"HS256".equals(header.path("alg").asText(""))) {
                return Optional.empty();
            }

            JsonNode payload = objectMapper.readTree(URL_DECODER.decode(parts[1]));
            long expEpoch = payload.path("exp").asLong(0L);
            if (expEpoch <= clock.instant().getEpochSecond()) {
                return Optional.empty();
            }

            String sub = payload.path("sub").asText("");
            String username = payload.path("usr").asText("");
            String role = payload.path("role").asText("");
            if (sub.isBlank() || username.isBlank() || role.isBlank()) {
                return Optional.empty();
            }

            Long agentId = Long.parseLong(sub);
            return Optional.of(new AuthenticatedAgent(agentId, username, role, Instant.ofEpochSecond(expEpoch)));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private byte[] sign(String signingInput) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(signingKey, HMAC_ALGORITHM));
        return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] resolveSigningKey(String rawSecret) {
        if (rawSecret == null || rawSecret.isBlank()) {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            log.warn("未配置 weftiq.auth.jwt-secret（WEFTIQ_JWT_SECRET），已生成本次启动临时密钥；生产环境请务必配置固定密钥，否则重启后已登录令牌将失效。");
            return random;
        }
        String trimmed = rawSecret.trim();
        if (trimmed.length() < 16) {
            log.warn("weftiq.auth.jwt-secret 长度不足 16 位，建议在生产环境使用更长的高熵密钥。");
        }
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return sha256.digest(trimmed.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("初始化 JWT 签名密钥失败", ex);
        }
    }
}
