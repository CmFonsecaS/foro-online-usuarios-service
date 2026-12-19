package cl.duoc.usuarios;

import java.time.Instant;
import java.util.Base64;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Genera JWT con el mismo formato que emite usuarios-service, para probar
 * los controladores con la seguridad real.
 */
public final class TokensDePrueba {

    /** Clave ficticia de 32 bytes: solo existe en las pruebas. */
    public static final String SECRETO = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    private TokensDePrueba() {
    }

    public static String bearer(Long userId, String email, String rol) {
        var clave = new SecretKeySpec(Base64.getDecoder().decode(SECRETO), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(email)
                .issuedAt(ahora)
                .expiresAt(ahora.plusSeconds(300))
                .claim("userId", userId)
                .claim("role", rol)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
