package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.AdminPreferencesUpdateRequest;
import com.carbon.carbondet.dto.AdminProfileResponse;
import com.carbon.carbondet.dto.AdminProfileUpdateRequest;
import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.service.AdminProfileService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/profile")
@PreAuthorize("hasRole('ADMIN')")
public class AdminProfileController {

    private final AdminProfileService adminProfileService;

    public AdminProfileController(AdminProfileService adminProfileService) {
        this.adminProfileService = adminProfileService;
    }

    @GetMapping
    public AdminProfileResponse getProfile(Authentication authentication) {
        return adminProfileService.getProfile(authentication.getName());
    }

    @PutMapping
    public AdminProfileResponse updateProfile(
            Authentication authentication,
            @Valid @RequestBody AdminProfileUpdateRequest request) {
        return adminProfileService.updateProfile(authentication.getName(), request);
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            Authentication authentication,
            @Valid @RequestBody PasswordChangeRequest request) {
        adminProfileService.changePassword(authentication.getName(), request);
    }

    @PatchMapping("/preferences")
    public AdminProfileResponse updatePreferences(
            Authentication authentication,
            @Valid @RequestBody AdminPreferencesUpdateRequest request) {
        return adminProfileService.updatePreferences(authentication.getName(), request);
    }

    @GetMapping("/photo")
    public ResponseEntity<byte[]> getProfilePhoto(Authentication authentication) {
        AdminProfileService.PhotoContent photo = adminProfileService.getProfilePhoto(authentication.getName());
        return ResponseEntity.ok()
                .contentType(photo.mediaType())
                .cacheControl(CacheControl.noStore())
                .body(photo.data());
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AdminProfileResponse uploadProfilePhoto(
            Authentication authentication,
            @RequestParam("file") MultipartFile file) {
        return adminProfileService.uploadProfilePhoto(authentication.getName(), file);
    }

    @DeleteMapping("/photo")
    public AdminProfileResponse deleteProfilePhoto(Authentication authentication) {
        return adminProfileService.deleteProfilePhoto(authentication.getName());
    }
}
