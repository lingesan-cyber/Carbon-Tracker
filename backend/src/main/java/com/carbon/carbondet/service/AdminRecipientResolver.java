package com.carbon.carbondet.service;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Resolves deduplicated administrator email recipients from active ADMIN accounts
 * (respecting per-admin email preferences) plus configured environment properties
 * ({@code carbon.admin.notification-emails} and {@code carbon.admin.email}).
 * Never hardcodes administrator email addresses.
 */
@Service
public class AdminRecipientResolver {

    private final UserRepository userRepository;

    @Value("${carbon.admin.email:}")
    private String configuredAdminEmail;

    @Value("${carbon.admin.notification-emails:}")
    private String configuredNotificationEmails;

    public AdminRecipientResolver(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public List<String> resolveRecipients(String preferenceCategory) {
        Set<String> recipients = new LinkedHashSet<>();
        Set<String> optedOut = new HashSet<>();

        List<User> activeAdmins = userRepository.findByRoleAndActiveTrue(Role.ADMIN);
        for (User admin : activeAdmins) {
            if (admin.getEmail() == null || admin.getEmail().isBlank()) {
                continue;
            }
            String normalized = admin.getEmail().trim().toLowerCase(Locale.ROOT);
            if (isAllowedForAdmin(admin, preferenceCategory)) {
                recipients.add(normalized);
            } else {
                optedOut.add(normalized);
            }
        }

        if (configuredNotificationEmails != null && !configuredNotificationEmails.isBlank()) {
            for (String raw : configuredNotificationEmails.split(",")) {
                String trimmed = raw.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty() && !optedOut.contains(trimmed)) {
                    recipients.add(trimmed);
                }
            }
        }

        if (configuredAdminEmail != null && !configuredAdminEmail.isBlank()) {
            String trimmed = configuredAdminEmail.trim().toLowerCase(Locale.ROOT);
            if (!optedOut.contains(trimmed)) {
                recipients.add(trimmed);
            }
        }

        return new ArrayList<>(recipients);
    }

    private boolean isAllowedForAdmin(User admin, String category) {
        if ("SECURITY".equalsIgnoreCase(category) || "SYSTEM".equalsIgnoreCase(category)) {
            // Critical system & security alerts bypass non-critical preference toggles
            return true;
        }
        if (!admin.isAdminEmailNotifications()) {
            return false;
        }
        if ("SUPPORT".equalsIgnoreCase(category)) {
            return admin.isAdminSupportTicketNotifications();
        }
        if ("ORGANIZATIONS".equalsIgnoreCase(category)
                || "ORGANIZATION_VERIFICATION".equalsIgnoreCase(category)) {
            return admin.isAdminOrgVerificationNotifications();
        }
        return true;
    }
}
