package com.linhtn.authory_service.config.security.provider;

import java.time.Instant;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import javax.crypto.SecretKey;

import jakarta.validation.constraints.Min;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.linhtn.authory_service.config.security.config.SecurityProperties;
import com.linhtn.authory_service.config.security.model.TokenType;
import com.linhtn.security_core.model.AuthenticatedUser;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@Component
public class JwtProvider {
    private final String secretKey;
    private final RsaKeyManager rsaKeyManager;

    @Min(1)
    private long accessExpiration;

    @Min(1)
    private long refreshExpiration;

    public JwtProvider(SecurityProperties securityProperties) {
        this(securityProperties, null);
    }

    @Autowired
    public JwtProvider(
            SecurityProperties securityProperties,
            @Autowired(required = false) RsaKeyManager rsaKeyManager) {
        this.secretKey =
                securityProperties.getJwt() != null
                        ? securityProperties.getJwt().getSecretKey()
                        : null;
        this.accessExpiration =
                securityProperties.getJwt() != null
                        ? securityProperties.getJwt().getAccessExpiration()
                        : 3600000L;
        this.refreshExpiration =
                securityProperties.getJwt() != null
                        ? securityProperties.getJwt().getRefreshExpiration()
                        : 604800000L;
        this.rsaKeyManager = rsaKeyManager;
    }

    private SecretKey getSignKey() {
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException("JWT secret key is not configured in authory-service");
        }
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private String buildToken(AuthenticatedUser user, long expiration, TokenType tokenType) {
        Instant now = Instant.now();
        var builder =
                Jwts.builder()
                        .subject(user.getUserId())
                        .issuedAt(Date.from(now))
                        .expiration(Date.from(now.plusMillis(expiration)))
                        .claim("jti", UUID.randomUUID().toString())
                        .claim("token_type", tokenType.name());

        if (tokenType != TokenType.MFA_PENDING && tokenType != TokenType.PASSWORD_RESET) {
            builder.claim("preferred_username", user.getUsername()).claim("email", user.getEmail());

            user.getAttribute("firstName", String.class)
                    .filter(name -> !name.isBlank())
                    .ifPresent(name -> builder.claim("given_name", name));

            user.getAttribute("lastName", String.class)
                    .filter(name -> !name.isBlank())
                    .ifPresent(name -> builder.claim("family_name", name));

            if (user.getRoles() != null && !user.getRoles().isEmpty()) {
                builder.claim("roles", user.getRoles());
            }
            if (user.getGroups() != null && !user.getGroups().isEmpty()) {
                builder.claim("groups", user.getGroups());
            }
            if (user.getResources() != null && !user.getResources().isEmpty()) {
                builder.claim("resources", user.getResources());
            }
            if (user.getPermissions() != null && !user.getPermissions().isEmpty()) {
                builder.claim("permissions", user.getPermissions());
            }
        }

        if (rsaKeyManager != null && rsaKeyManager.isRsaEnabled()) {
            return builder.header()
                    .keyId(RsaKeyManager.KEY_ID)
                    .and()
                    .signWith(rsaKeyManager.getPrivateKey())
                    .compact();
        } else {
            return builder.signWith(getSignKey()).compact();
        }
    }

    private Claims extractAllClaims(String token) {
        try {
            var parserBuilder = Jwts.parser();
            if (rsaKeyManager != null && rsaKeyManager.isRsaEnabled()) {
                parserBuilder.verifyWith(rsaKeyManager.getPublicKey());
            } else {
                parserBuilder.verifyWith(getSignKey());
            }
            return parserBuilder.build().parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid or expired token", e);
        }
    }

    private <T> T extractClaims(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    public String generateToken(AuthenticatedUser user, TokenType tokenType) {
        long expiration;
        if (tokenType.equals(TokenType.MFA_PENDING)) {
            expiration = 300000L; // 5 minutes
        } else if (tokenType.equals(TokenType.ACCESS)) {
            expiration = accessExpiration;
        } else {
            expiration = refreshExpiration;
        }
        return buildToken(user, expiration, tokenType);
    }

    public TokenType extractTokenType(String token) {
        try {
            String rawType = extractClaims(token, claims -> claims.get("token_type", String.class));
            if (rawType == null || rawType.isBlank()) {
                return null;
            }
            return TokenType.valueOf(rawType);
        } catch (Exception e) {
            return null;
        }
    }

    public UUID extractUserId(String token) {
        String sub = extractClaims(token, Claims::getSubject);
        if (sub != null && !sub.isBlank()) {
            try {
                return UUID.fromString(sub);
            } catch (IllegalArgumentException ignored) {
            }
        }
        String uid = extractClaims(token, claims -> claims.get("uid", String.class));
        return uid != null ? UUID.fromString(uid) : null;
    }

    public String extractUsername(String token) {
        String preferredUsername =
                extractClaims(token, claims -> claims.get("preferred_username", String.class));
        if (preferredUsername != null && !preferredUsername.isBlank()) {
            return preferredUsername;
        }
        return extractClaims(token, claims -> claims.get("username", String.class));
    }

    public String extractJti(String token) {
        return extractClaims(token, claims -> claims.get("jti", String.class));
    }

    public Date extractExpiration(String token) {
        return extractClaims(token, Claims::getExpiration);
    }

    public String extractEmail(String token) {
        return extractClaims(token, claims -> claims.get("email", String.class));
    }

    @SuppressWarnings("unchecked")
    public Set<String> extractRoles(String token) {
        try {
            List<String> roles = extractClaims(token, claims -> claims.get("roles", List.class));
            return roles != null ? new HashSet<>(roles) : Collections.emptySet();
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    @SuppressWarnings("unchecked")
    public AuthenticatedUser extractUser(String token) {
        try {
            Claims claims = extractAllClaims(token);
            String username = claims.get("preferred_username", String.class);
            if (username == null || username.isBlank()) {
                username = claims.get("username", String.class);
            }
            if (username == null || username.isBlank()) {
                return null;
            }

            String userId = claims.getSubject();
            if (userId == null || userId.isBlank()) {
                userId = claims.get("uid", String.class);
            }
            if (userId == null || userId.isBlank()) {
                userId = username;
            }

            String email = claims.get("email", String.class);
            String firstName = claims.get("given_name", String.class);
            String lastName = claims.get("family_name", String.class);

            List<String> rolesList = claims.get("roles", List.class);
            Set<String> roles =
                    rolesList != null ? new HashSet<>(rolesList) : Collections.emptySet();

            List<String> groupsList = claims.get("groups", List.class);
            Set<String> groups =
                    groupsList != null ? new HashSet<>(groupsList) : Collections.emptySet();

            List<String> resourcesList = claims.get("resources", List.class);
            Set<String> resources =
                    resourcesList != null ? new HashSet<>(resourcesList) : Collections.emptySet();

            List<String> permissionsList = claims.get("permissions", List.class);
            Set<String> permissions =
                    permissionsList != null
                            ? new HashSet<>(permissionsList)
                            : Collections.emptySet();

            var builder =
                    AuthenticatedUser.builder()
                            .userId(userId)
                            .username(username)
                            .email(email)
                            .roles(roles)
                            .groups(groups)
                            .resources(resources)
                            .permissions(permissions);

            if (firstName != null && !firstName.isBlank()) {
                builder.attribute("firstName", firstName);
            }
            if (lastName != null && !lastName.isBlank()) {
                builder.attribute("lastName", lastName);
            }

            return builder.build();
        } catch (Exception e) {
            return null;
        }
    }

    public boolean validateToken(String token) {
        try {
            return !isTokenExpired(token);
        } catch (Exception e) {
            return false;
        }
    }

    public Boolean validateToken(String token, String username) {
        try {
            final String extractedUsername = extractUsername(token);
            return (extractedUsername != null
                    && extractedUsername.equals(username)
                    && !isTokenExpired(token));
        } catch (Exception e) {
            return false;
        }
    }
}
