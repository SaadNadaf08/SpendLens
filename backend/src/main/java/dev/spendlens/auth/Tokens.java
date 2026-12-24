package dev.spendlens.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.time.Instant;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class Tokens {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final String HEADER = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
    private final SecretKeySpec key;
    private final ObjectMapper json;

    public Tokens(@Value("${JWT_SECRET}") String secret, ObjectMapper json) {
        if (secret.getBytes(UTF_8).length < 32) throw new IllegalArgumentException("JWT_SECRET requires 32 bytes");
        key = new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256");
        this.json = json;
    }

    private static String encode(String value) {
        return ENCODER.encodeToString(value.getBytes(UTF_8));
    }

    private byte[] sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(value.getBytes(UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    String issue(UUID id) {
        long expiry = Instant.now().getEpochSecond() + 3600;
        String body = HEADER + "." + encode("{\"sub\":\"" + id + "\",\"exp\":" + expiry + "}");
        return body + "." + ENCODER.encodeToString(sign(body));
    }

    UUID verify(String token) {
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || !HEADER.equals(parts[0])) return null;
        try {
            if (!MessageDigest.isEqual(sign(HEADER + "." + parts[1]), Base64.getUrlDecoder().decode(parts[2]))) return null;
            var claims = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
            if (claims.path("exp").asLong() <= Instant.now().getEpochSecond()) return null;
            return UUID.fromString(claims.path("sub").asText());
        } catch (IllegalArgumentException | java.io.IOException e) {
            return null;
        }
    }
}
