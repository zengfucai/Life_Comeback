package com.lifecomeback.config;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 登录令牌：HMAC-SHA256 签名的自包含令牌，并优先存入 Redis（支持多实例共享），
 * 当 Redis 不可用时自动降级为进程内存储，保证本地开发也能直接跑通。
 */
@Service
@RequiredArgsConstructor
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final String REDIS_PREFIX = "lc:token:";
    private static final Base64.Encoder B64_URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_URL_DECODER = Base64.getUrlDecoder();

    private final StringRedisTemplate redisTemplate;
    private final GameProperties props;

    private final Map<String, Long> memoryTokens = new ConcurrentHashMap<>();

    public String issue(Long accountId) {
        long exp = System.currentTimeMillis() + props.getAuth().getTokenTtlHours() * 3600_000L;
        String payload = accountId + ":" + exp;
        String payloadEncoded = B64_URL.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sig = sign(payloadEncoded);
        String token = payloadEncoded + "." + sig;
        long ttlSeconds = props.getAuth().getTokenTtlHours() * 3600L;
        try {
            redisTemplate.opsForValue().set(REDIS_PREFIX + token, String.valueOf(accountId), ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("Redis 不可用，令牌降级存储到内存: {}", e.getMessage());
            memoryTokens.put(token, exp);
        }
        return token;
    }

    /** 校验令牌并返回账户 ID；无效返回 null */
    public Long resolve(String token) {
        if (token == null || token.isBlank()) return null;
        int dot = token.indexOf('.');
        if (dot <= 0 || dot >= token.length() - 1) return null;
        String payloadEncoded = token.substring(0, dot);
        String sig = token.substring(dot + 1);
        if (!MessageDigest.isEqual(sign(payloadEncoded).getBytes(StandardCharsets.UTF_8),
                sig.getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try {
            String tokenKey = REDIS_PREFIX + token;
            String cached = null;
            try {
                cached = redisTemplate.opsForValue().get(tokenKey);
            } catch (Exception e) {
                log.debug("Redis 不可用，从内存校验令牌: {}", e.getMessage());
            }
            if (cached != null) {
                return Long.parseLong(cached);
            }
            Long exp = memoryTokens.get(token);
            if (exp != null && exp < System.currentTimeMillis()) {
                memoryTokens.remove(token);
                return null;
            }
            // 无状态兜底：签名有效且未过期的自包含令牌在服务重启 / 多实例场景下仍可解析
            String payload = new String(B64_URL_DECODER.decode(payloadEncoded), StandardCharsets.UTF_8);
            String[] parts = payload.split(":");
            if (parts.length < 2) return null;
            long payloadExp = Long.parseLong(parts[1]);
            if (payloadExp < System.currentTimeMillis()) return null;
            return Long.parseLong(parts[0]);
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String payloadEncoded) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(props.getAuth().getTokenSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payloadEncoded.getBytes(StandardCharsets.UTF_8));
            return B64_URL.encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("令牌签名失败", e);
        }
    }
}