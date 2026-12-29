package com.carbon.carbondet.security;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_CONFIGURED_SECRET =
            "test-configured-jwt-signing-key-at-least-32-bytes";
    private static final String SHORT_SECRET = "too-short-secret";

    private static MockEnvironment envWithProfile(String profile) {
        MockEnvironment env = new MockEnvironment();
        if (profile != null) {
            env.setActiveProfiles(profile);
        }
        return env;
    }

    @Test
    @DisplayName("Non-prod with empty secret generates distinct ephemeral keys and logs WARN")
    void nonProdEmptySecretUsesEphemeralKeyAndWarns() {
        Logger logger = (Logger) LoggerFactory.getLogger(JwtService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            JwtService first = new JwtService("", 86_400_000L, envWithProfile("local"));
            JwtService second = new JwtService("   ", 86_400_000L, envWithProfile("local"));

            User user = new User();
            user.setId(11L);
            user.setEmail("user@example.com");

            String token = first.generateToken(user.getEmail(), user.getId());
            assertThat(first.extractEmail(token)).isEqualTo("user@example.com");
            assertThat(first.extractUserId(token)).isEqualTo(11L);
            assertThat(first.isTokenValid(token, user)).isTrue();

            // Different startup instance must generate a different ephemeral signing key
            assertThat(second.isTokenValid(token, user)).isFalse();

            assertThat(appender.list)
                    .anySatisfy(event -> {
                        assertThat(event.getLevel()).isEqualTo(Level.WARN);
                        assertThat(event.getFormattedMessage())
                                .contains("ephemeral")
                                .contains("restart");
                    });
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    @DisplayName("Non-prod with valid configured secret preserves tokens across instances")
    void nonProdConfiguredSecretPersistsAcrossInstances() {
        JwtService first = new JwtService(TEST_CONFIGURED_SECRET, 86_400_000L, envWithProfile("local"));
        JwtService second = new JwtService(TEST_CONFIGURED_SECRET, 86_400_000L, envWithProfile("local"));

        Organization org = new Organization();
        org.setId(7L);
        org.setEmail("org@example.com");

        String orgToken = first.generateOrganizationToken(org.getEmail(), org.getId());
        assertThat(second.extractAccountType(orgToken)).isEqualTo("ORGANIZATION");
        assertThat(second.extractOrganizationId(orgToken)).isEqualTo(7L);
        assertThat(second.isOrganizationTokenValid(orgToken, org)).isTrue();
    }

    @Test
    @DisplayName("Non-prod rejects short configured secret")
    void nonProdShortSecretThrows() {
        assertThatThrownBy(() -> new JwtService(SHORT_SECRET, 86_400_000L, envWithProfile("local")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    @DisplayName("Production rejects missing or blank JWT_SECRET")
    void prodEmptySecretThrows() {
        assertThatThrownBy(() -> new JwtService("", 86_400_000L, envWithProfile("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be set");

        assertThatThrownBy(() -> new JwtService("   ", 86_400_000L, envWithProfile("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be set");
    }

    @Test
    @DisplayName("Production rejects short JWT_SECRET")
    void prodShortSecretThrows() {
        assertThatThrownBy(() -> new JwtService(SHORT_SECRET, 86_400_000L, envWithProfile("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    @DisplayName("Production accepts valid configured JWT_SECRET")
    void prodValidSecretWorks() {
        JwtService first = new JwtService(TEST_CONFIGURED_SECRET, 0L, envWithProfile("prod"));
        JwtService second = new JwtService(TEST_CONFIGURED_SECRET, 86_400_000L, envWithProfile("prod"));

        String token = first.generateToken("admin@example.com", 1L);
        assertThat(second.isTokenValid(token, "admin@example.com")).isTrue();
        assertThat(second.extractUserId(token)).isEqualTo(1L);
    }
}
