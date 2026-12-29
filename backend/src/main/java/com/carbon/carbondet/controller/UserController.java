package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.dto.ProfileUpdateRequest;
import com.carbon.carbondet.dto.UserPreferencesRequest;
import com.carbon.carbondet.dto.UserResponse;
import com.carbon.carbondet.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final AuthService authService;

    public UserController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/profile")
    public UserResponse profile(Authentication authentication) {
        return authService.profile(authentication.getName());
    }

    @PutMapping("/profile")
    public UserResponse updateProfile(Authentication authentication,
                                      @Valid @RequestBody ProfileUpdateRequest request) {
        return authService.updateProfile(authentication.getName(), request);
    }

    @PutMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Authentication authentication,
                               @Valid @RequestBody PasswordChangeRequest request) {
        if (!(authentication.getDetails() instanceof Long userId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authenticated user identity is unavailable");
        }
        authService.changePassword(userId, request);
    }

    @PatchMapping("/preferences")
    public UserResponse updatePreferences(
            Authentication authentication,
            @Valid @RequestBody UserPreferencesRequest request) {
        return authService.updatePreferences(authentication.getName(), request);
    }
}
