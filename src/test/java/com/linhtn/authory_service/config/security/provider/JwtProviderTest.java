package com.linhtn.authory_service.config.security.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.linhtn.authory_service.config.security.config.SecurityProperties;
import com.linhtn.authory_service.config.security.model.TokenType;
import com.linhtn.security_core.model.AuthenticatedUser;

class JwtProviderTest {

    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties();
        SecurityProperties.JwtConfig jwtConfig = new SecurityProperties.JwtConfig();
        // 256-bit key in Base64
        byte[] key = new byte[32];
        for (int i = 0; i < 32; i++) {
            key[i] = (byte) (i + 1);
        }
        jwtConfig.setSecretKey(Base64.getEncoder().encodeToString(key));
        properties.setJwt(jwtConfig);

        jwtProvider = new JwtProvider(properties);
    }

    @Test
    @DisplayName("Should generate token and extract user with all claims statelessly")
    void shouldGenerateAndExtractUserStatelessly() {
        String userId = UUID.randomUUID().toString();
        AuthenticatedUser user =
                AuthenticatedUser.builder()
                        .userId(userId)
                        .username("alice")
                        .email("alice@example.com")
                        .roles(Set.of("ADMIN", "USER"))
                        .groups(Set.of("ADMIN_GROUP"))
                        .resources(Set.of("USER_MANAGEMENT"))
                        .permissions(Set.of("USER:READ", "USER:WRITE"))
                        .build();

        String token = jwtProvider.generateToken(user, TokenType.ACCESS);
        assertThat(token).isNotNull().isNotBlank();

        AuthenticatedUser extracted = jwtProvider.extractUser(token);
        assertThat(extracted).isNotNull();
        assertThat(extracted.getUserId()).isEqualTo(userId);
        assertThat(extracted.getUsername()).isEqualTo("alice");
        assertThat(extracted.getEmail()).isEqualTo("alice@example.com");
        assertThat(extracted.getRoles()).containsExactlyInAnyOrder("ADMIN", "USER");
        assertThat(extracted.getGroups()).containsExactly("ADMIN_GROUP");
        assertThat(extracted.getResources()).containsExactly("USER_MANAGEMENT");
        assertThat(extracted.getPermissions()).containsExactlyInAnyOrder("USER:READ", "USER:WRITE");
    }

    @Test
    @DisplayName("Should return null when extractUser is called with invalid token")
    void shouldReturnNullForInvalidToken() {
        AuthenticatedUser user = jwtProvider.extractUser("invalid.jwt.token");
        assertThat(user).isNull();
    }

    @Test
    @DisplayName("Should tag token_type claim and omit authorities on MFA_PENDING tokens")
    void shouldTagTokenTypeAndStripAuthoritiesForMfaPending() {
        String userId = UUID.randomUUID().toString();
        AuthenticatedUser user =
                AuthenticatedUser.builder()
                        .userId(userId)
                        .username("alice")
                        .email("alice@example.com")
                        .roles(Set.of("ADMIN"))
                        .permissions(Set.of("USER:WRITE"))
                        .build();

        String accessToken = jwtProvider.generateToken(user, TokenType.ACCESS);
        String mfaPendingToken = jwtProvider.generateToken(user, TokenType.MFA_PENDING);

        assertThat(jwtProvider.extractTokenType(accessToken)).isEqualTo(TokenType.ACCESS);
        assertThat(jwtProvider.extractTokenType(mfaPendingToken)).isEqualTo(TokenType.MFA_PENDING);
        assertThat(jwtProvider.extractUserId(mfaPendingToken)).isEqualTo(UUID.fromString(userId));
        assertThat(jwtProvider.extractRoles(mfaPendingToken)).isEmpty();
        assertThat(jwtProvider.extractUser(mfaPendingToken)).isNull();
    }
}
