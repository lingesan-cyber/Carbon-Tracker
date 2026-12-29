package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OAuth2AuthorizationCodeServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtService jwtService;

    private OAuth2AuthorizationCodeService codeService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        codeService = new OAuth2AuthorizationCodeService(redisTemplate, userRepository, jwtService);
    }

    @Test
    @DisplayName("Should create 60-second authorization code and store in namespaced Redis key")
    void shouldCreateAuthorizationCodeInRedis() {
        Long userId = 42L;

        String code = codeService.createAuthorizationCode(userId);

        assertThat(code).isNotBlank();
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> valCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);

        verify(valueOperations).set(keyCaptor.capture(), valCaptor.capture(), ttlCaptor.capture());
        assertThat(keyCaptor.getValue()).isEqualTo("oauth2:auth_code:" + code);
        assertThat(valCaptor.getValue()).isEqualTo("42");
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("Should exchange valid code, delete it atomically, and return login payload")
    void shouldExchangeValidCodeSuccessfully() {
        String code = "valid-test-code-12345";
        String redisKey = "oauth2:auth_code:" + code;

        when(valueOperations.getAndDelete(redisKey)).thenReturn("42");

        User user = new User();
        user.setId(42L);
        user.setName("Alex Rivera");
        user.setEmail("alex@example.com");
        user.setRole(Role.USER);
        user.setActive(true);

        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(jwtService.generateToken("alex@example.com", 42L)).thenReturn("mocked-jwt-token-42");

        Map<String, Object> result = codeService.exchangeCode(code);

        assertThat(result.get("token")).isEqualTo("mocked-jwt-token-42");
        assertThat(result.get("id")).isEqualTo(42L);
        assertThat(result.get("name")).isEqualTo("Alex Rivera");
        assertThat(result.get("email")).isEqualTo("alex@example.com");
        assertThat(result.get("role")).isEqualTo("USER");
        assertThat(result.get("message")).isEqualTo("Login successful");
    }

    @Test
    @DisplayName("Should reject exchange if code is expired, invalid or already consumed")
    void shouldRejectInvalidOrReusedCode() {
        String code = "expired-code";
        String redisKey = "oauth2:auth_code:" + code;

        when(valueOperations.getAndDelete(redisKey)).thenReturn(null);

        assertThatThrownBy(() -> codeService.exchangeCode(code))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    ResponseStatusException rse = (ResponseStatusException) ex;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(rse.getReason()).contains("Invalid, expired, or already used");
                });

        verify(userRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("Should reject exchange if user is deactivated")
    void shouldRejectDeactivatedUser() {
        String code = "deactivated-user-code";
        String redisKey = "oauth2:auth_code:" + code;

        when(valueOperations.getAndDelete(redisKey)).thenReturn("88");

        User user = new User();
        user.setId(88L);
        user.setEmail("inactive@example.com");
        user.setActive(false);

        when(userRepository.findById(88L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> codeService.exchangeCode(code))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    ResponseStatusException rse = (ResponseStatusException) ex;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(rse.getReason()).contains("Account is deactivated");
                });

        verify(jwtService, never()).generateToken(anyString(), anyLong());
    }

    @Test
    @DisplayName("Should reject blank code with 400 Bad Request")
    void shouldRejectBlankCode() {
        assertThatThrownBy(() -> codeService.exchangeCode("  "))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    ResponseStatusException rse = (ResponseStatusException) ex;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }
}
