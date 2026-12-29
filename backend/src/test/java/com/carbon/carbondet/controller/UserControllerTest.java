package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.ProfileUpdateRequest;
import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.dto.UserResponse;
import com.carbon.carbondet.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class UserControllerTest {

    @Test
    void profileOperationsAlwaysUseAuthenticatedPrincipal() {
        AuthService authService = mock(AuthService.class);
        UserController controller = new UserController(authService);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "user-a@example.com", null);
        ProfileUpdateRequest request = new ProfileUpdateRequest(
                "User A", "user-a@example.com", "City", "Country",
                "Bicycle", "Vegan", 2, "Reduce emissions", new BigDecimal("20"));
        UserResponse response = new UserResponse(
                1L, "User A", "user-a@example.com", "USER", true,
                "City", "Country", "Bicycle", "Vegan", 2,
                "Reduce emissions", new BigDecimal("20"));
        when(authService.profile("user-a@example.com")).thenReturn(response);
        when(authService.updateProfile("user-a@example.com", request)).thenReturn(response);

        assertThat(controller.profile(authentication)).isSameAs(response);
        assertThat(controller.updateProfile(authentication, request)).isSameAs(response);

        verify(authService).profile("user-a@example.com");
        verify(authService).updateProfile("user-a@example.com", request);
        verifyNoMoreInteractions(authService);
    }

    @Test
    void passwordChangeUsesAuthenticatedUserIdFromSecurityDetails() {
        AuthService authService = mock(AuthService.class);
        UserController controller = new UserController(authService);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "user-a@example.com", null);
        ((UsernamePasswordAuthenticationToken) authentication).setDetails(42L);
        PasswordChangeRequest request = new PasswordChangeRequest("current", "newPassword", "newPassword");

        controller.changePassword(authentication, request);

        verify(authService).changePassword(42L, request);
    }
}
