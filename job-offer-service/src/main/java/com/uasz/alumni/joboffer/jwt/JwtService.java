package com.uasz.alumni.joboffer.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import com.uasz.alumni.joboffer.security.AuthenticatedUser;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Validation des access tokens émis par user-service (même JWT_SECRET et même JWT_ISSUER dans tous les services).
 * Claims lus : sub = id utilisateur, role, email, name et companyId (fiche entreprise du compte ENTREPRISE, ALUM-168).
 * Le rôle vient du jeton : une suspension n'est donc effective ici qu'à l'expiration du jeton
 * (durée courte, voir JWT_ACCESS_TTL).
 * Jetons de service (ADR-0010, ALUM-271) : émetteur {@code service-token.issuer}, rôle SERVICE et {@code aud}
 * contenant le nom de ce service ; ils n'ouvrent que {@code /internal/**}.
 */
@Service
public class JwtService {

    public static final String SERVICE_ROLE = "SERVICE";

    private final SecretKey key;
    private final String issuer;
    private final String serviceIssuer;
    private final String serviceName;

    /** Jetons utilisateurs seulement (tests unitaires). */
    public JwtService(String secret, String issuer) {
        this(secret, issuer, null, null);
    }

    @Autowired
    public JwtService(@Value("${jwt.secret}") String secret, @Value("${jwt.issuer}") String issuer,
                      @Value("${service-token.issuer}") String serviceIssuer,
                      @Value("${spring.application.name}") String serviceName) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("jwt.secret (JWT_SECRET) manquant : lancez 'make setup'");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("jwt.secret (JWT_SECRET) doit être encodé en Base64", e);
        }
        if (bytes.length < 32) {
            throw new IllegalStateException("jwt.secret doit faire au moins 32 octets une fois décodé");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("jwt.issuer (JWT_ISSUER) manquant");
        }
        if (serviceIssuer != null && serviceIssuer.equals(issuer)) {
            throw new IllegalStateException("service-token.issuer doit être différent de jwt.issuer");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.issuer = issuer;
        this.serviceIssuer = serviceIssuer;
        this.serviceName = serviceName;
    }

    /** Utilisateur du jeton si signature, émetteur et expiration sont valides, sinon vide. */
    public Optional<AuthenticatedUser> parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            String role = claims.get("role", String.class);
            if (role == null || role.isBlank()) {
                return Optional.empty();
            }
            if (serviceIssuer != null && serviceIssuer.equals(claims.getIssuer())) {
                Set<String> audience = claims.getAudience();
                return SERVICE_ROLE.equals(role) && audience != null && audience.contains(serviceName)
                        ? Optional.of(new AuthenticatedUser(null, null, SERVICE_ROLE))
                        : Optional.empty();
            }
            if (!issuer.equals(claims.getIssuer()) || SERVICE_ROLE.equals(role)) {
                return Optional.empty();
            }
            String rawCompanyId = claims.get("companyId", String.class);
            UUID companyId = rawCompanyId == null || rawCompanyId.isBlank() ? null : UUID.fromString(rawCompanyId);
            return Optional.of(new AuthenticatedUser(
                    UUID.fromString(claims.getSubject()), claims.get("email", String.class), role,
                    claims.get("name", String.class), companyId));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
