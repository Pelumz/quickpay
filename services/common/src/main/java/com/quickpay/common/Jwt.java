package com.quickpay.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Small HS256 JWT: auth-service signs, every other service checks with the shared secret. */
@Component
public class Jwt {
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();
    private final byte[] secret;
    private final ObjectMapper mapper = new ObjectMapper();

    public Jwt(@Value("${QP_JWT_SECRET:quickpay-local-jwt-secret-change-me}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(Principal p, long ttlSeconds) {
        try {
            Map<String, Object> claims = new LinkedHashMap<>();
            claims.put("sub", String.valueOf(p.userId()));
            claims.put("email", p.email());
            claims.put("name", p.name());
            claims.put("role", p.role());
            claims.put("mid", p.merchantId());
            claims.put("team", p.teamRole());
            claims.put("exp", Instant.now().getEpochSecond() + ttlSeconds);
            String header = ENC.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String body = ENC.encodeToString(mapper.writeValueAsBytes(claims));
            return header + "." + body + "." + ENC.encodeToString(hmac(header + "." + body));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    public Principal verify(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) return null;
            byte[] expected = hmac(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected, DEC.decode(parts[2]))) return null;
            Map<String, Object> c = mapper.readValue(DEC.decode(parts[1]), Map.class);
            long exp = ((Number) c.get("exp")).longValue();
            if (Instant.now().getEpochSecond() > exp) return null;
            return new Principal(Long.valueOf((String) c.get("sub")), (String) c.get("email"), (String) c.get("name"),
                    (String) c.get("role"), (String) c.get("mid"), (String) c.get("team"));
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] hmac(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }
}
