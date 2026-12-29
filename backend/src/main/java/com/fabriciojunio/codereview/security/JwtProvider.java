package com.fabriciojunio.codereview.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimNames;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Set;

/**
 * Emite e confere o token de acesso.
 *
 * O algoritmo é fixo: só HS256 é aceito, venha o que vier no cabeçalho do
 * token. Token sem assinatura ou cifrado (JWE) é recusado antes de qualquer
 * leitura do conteúdo.
 */
@Component
@Slf4j
public class JwtProvider {

    private static final JWSAlgorithm ALGORITHM = JWSAlgorithm.HS256;
    private static final int MINIMUM_KEY_BYTES = 32;

    private final MACSigner signer;
    private final DefaultJWTProcessor<SecurityContext> processor;
    private final long expirationMs;

    public JwtProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration-ms:86400000}") long expirationMs) {
        byte[] key = Base64.getDecoder().decode(secret);
        if (key.length < MINIMUM_KEY_BYTES) {
            throw new IllegalArgumentException("jwt.secret precisa ter pelo menos 256 bits");
        }
        this.signer = createSigner(key);
        this.processor = createProcessor(key);
        this.expirationMs = expirationMs;
    }

    public String generateToken(String email) {
        Instant now = Instant.now();
        SignedJWT token = new SignedJWT(
                new JWSHeader(ALGORITHM),
                new JWTClaimsSet.Builder()
                        .subject(email)
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusMillis(expirationMs)))
                        .build());
        try {
            token.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Falha ao assinar o token", e);
        }
        return token.serialize();
    }

    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (IllegalArgumentException e) {
            log.warn("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }

    private JWTClaimsSet parseClaims(String token) {
        if (token == null) {
            throw new IllegalArgumentException("token ausente");
        }
        try {
            return processor.process(token, null);
        } catch (ParseException | BadJOSEException | JOSEException e) {
            throw new IllegalArgumentException("token recusado (" + e.getClass().getSimpleName() + ")", e);
        }
    }

    private static MACSigner createSigner(byte[] key) {
        try {
            return new MACSigner(key);
        } catch (JOSEException e) {
            throw new IllegalArgumentException("jwt.secret inválido", e);
        }
    }

    private static DefaultJWTProcessor<SecurityContext> createProcessor(byte[] key) {
        var claimsVerifier = new DefaultJWTClaimsVerifier<SecurityContext>(
                null, Set.of(JWTClaimNames.SUBJECT, JWTClaimNames.EXPIRATION_TIME));
        // Emissor e verificador são o mesmo processo: não há relógio diferente para compensar.
        claimsVerifier.setMaxClockSkew(0);

        var jwtProcessor = new DefaultJWTProcessor<SecurityContext>();
        jwtProcessor.setJWSKeySelector(new JWSVerificationKeySelector<>(ALGORITHM, new ImmutableSecret<>(key)));
        jwtProcessor.setJWTClaimsSetVerifier(claimsVerifier);
        return jwtProcessor;
    }
}
