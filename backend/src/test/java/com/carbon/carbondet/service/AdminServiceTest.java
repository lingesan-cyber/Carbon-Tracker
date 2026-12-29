package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.AdminUserResponse;
import com.carbon.carbondet.dto.AdminUserUpdateRequest;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Badge;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.UserBadge;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ActivityLogRepository activityRepository;
    @Mock
    private GoalRepository goalRepository;
    @Mock
    private UserBadgeRepository userBadgeRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private CacheInvalidationService cacheInvalidationService;

    private AdminService adminService;

    @BeforeEach
    void setUp() {
        adminService = new AdminService(
                userRepository, activityRepository, goalRepository, userBadgeRepository, passwordEncoder, cacheInvalidationService);
    }

    @Test
    @DisplayName("Admin deletion of user invalidates that user's dashboard and analytics cache")
    void deleteUserInvokesCacheInvalidation() {
        User user = new User();
        user.setId(42L);
        user.setEmail("deleted.user@example.com");
        user.setRole(Role.USER);

        when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        adminService.delete(42L);

        verify(userRepository).delete(user);
        verify(cacheInvalidationService).evictEmailMapping("deleted.user@example.com");
        verify(cacheInvalidationService).evictUserCaches(42L);
    }

    @Test
    @DisplayName("Cannot delete the last administrator and does not invalidate cache")
    void cannotDeleteLastAdmin() {
        User admin = new User();
        admin.setId(1L);
        admin.setEmail("admin@example.com");
        admin.setRole(Role.ADMIN);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRole(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> adminService.delete(1L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(userRepository, never()).delete(any());
        verify(cacheInvalidationService, never()).evictUserCaches(any());
        verify(cacheInvalidationService, never()).evictEmailMapping(any());
    }

    @Test
    @DisplayName("Non-existent user deletion fails and does not invalidate cache")
    void nonExistentUserDeletionFails() {
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminService.delete(999L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(userRepository, never()).delete(any());
        verify(cacheInvalidationService, never()).evictUserCaches(any());
        verify(cacheInvalidationService, never()).evictEmailMapping(any());
    }

    @Test
    @DisplayName("userDetails safely loads user information, activities, nullable goals, badges, and category summaries")
    void userDetailsReturnsStructuredDataSafely() {
        User user = new User();
        user.setId(5L);
        user.setName("Test User");
        user.setEmail("test.user@example.com");
        user.setRole(Role.USER);
        user.setActive(true);

        when(userRepository.findById(5L)).thenReturn(Optional.of(user));

        ActivityLog act1 = new ActivityLog();
        act1.setId(101L);
        act1.setUser(user);
        act1.setCategory("TRANSPORTATION");
        act1.setActivityType("petrol_car");
        act1.setQuantity(new BigDecimal("20.0"));
        act1.setUnit("km");
        act1.setLogDate(LocalDate.now());
        act1.setCo2eKg(new BigDecimal("3.84"));

        ActivityLog act2 = new ActivityLog();
        act2.setId(102L);
        act2.setUser(user);
        act2.setCategory("ENERGY");
        act2.setActivityType("grid_electricity");
        act2.setQuantity(new BigDecimal("50.0"));
        act2.setUnit("kWh");
        act2.setLogDate(LocalDate.now().minusDays(2));
        act2.setCo2eKg(new BigDecimal("19.25"));

        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(5L))
                .thenReturn(List.of(act1, act2));

        // Goal with null endDate to test null-safety
        Goal goal = new Goal();
        goal.setId(1L);
        goal.setTitle("Reduce commute emissions");
        goal.setStatus(GoalStatus.ACTIVE);
        goal.setTargetValue(new BigDecimal("50"));
        goal.setCurrentValue(new BigDecimal("10"));
        goal.setStartDate(LocalDate.now().minusDays(10));
        goal.setEndDate(null);

        when(goalRepository.findAllByUserIdOrderByStartDateDesc(5L)).thenReturn(List.of(goal));

        // User badge with loaded badge
        Badge badge = new Badge();
        badge.setName("Eco Starter");
        UserBadge ub = new UserBadge();
        ub.setId(201L);
        ub.setBadge(badge);
        ub.setEarnedAt(OffsetDateTime.now());

        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(5L)).thenReturn(List.of(ub));

        Map<String, Object> details = adminService.userDetails(5L);

        assertThat(details).isNotNull();
        assertThat(details).containsKey("user");
        assertThat(details).containsKey("activities");
        assertThat(details).containsKey("goals");
        assertThat(details).containsKey("badges");
        assertThat(details).containsKey("categoryCounts");
        assertThat(details).containsKey("categoryEmissions");

        AdminUserResponse summary = (AdminUserResponse) details.get("user");
        assertThat(summary.name()).isEqualTo("Test User");
        assertThat(summary.totalActivities()).isEqualTo(2);
        assertThat(summary.totalEmissions()).isEqualByComparingTo(new BigDecimal("23.09"));

        @SuppressWarnings("unchecked")
        Map<String, Long> categoryCounts = (Map<String, Long>) details.get("categoryCounts");
        assertThat(categoryCounts.get("TRANSPORTATION")).isEqualTo(1L);
        assertThat(categoryCounts.get("ENERGY")).isEqualTo(1L);
    }

    @Test
    @DisplayName("updateUser updates name and email successfully and invalidates cache")
    void updateUserUpdatesNameAndEmail() {
        User user = new User();
        user.setId(7L);
        user.setName("Old Name");
        user.setEmail("old.email@example.com");
        user.setPasswordHash("hashed_old_password");
        user.setRole(Role.USER);

        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("new.email@example.com", 7L)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserUpdateRequest request = new AdminUserUpdateRequest("New Name", "new.email@example.com", null);
        AdminUserResponse response = adminService.updateUser(7L, request);

        assertThat(response.name()).isEqualTo("New Name");
        assertThat(response.email()).isEqualTo("new.email@example.com");
        assertThat(user.getPasswordHash()).isEqualTo("hashed_old_password");

        verify(cacheInvalidationService).evictEmailMapping("old.email@example.com");
        verify(cacheInvalidationService).evictEmailMapping("new.email@example.com");
        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    @Test
    @DisplayName("updateUser securely hashes new password when provided")
    void updateUserHashesNewPassword() {
        User user = new User();
        user.setId(8L);
        user.setName("John Doe");
        user.setEmail("john@example.com");
        user.setPasswordHash("old_hash");
        user.setRole(Role.USER);

        when(userRepository.findById(8L)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("john@example.com", 8L)).thenReturn(false);
        when(passwordEncoder.encode("brandNewSecret123")).thenReturn("new_bcrypt_hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserUpdateRequest request = new AdminUserUpdateRequest("John Doe", "john@example.com", "brandNewSecret123");
        AdminUserResponse response = adminService.updateUser(8L, request);

        assertThat(response.name()).isEqualTo("John Doe");
        assertThat(user.getPasswordHash()).isEqualTo("new_bcrypt_hash");
        verify(passwordEncoder).encode("brandNewSecret123");
    }

    @Test
    @DisplayName("users batch-enriches ORGANIZATION, EMPLOYEE, and INDIVIDUAL identity labels without N+1 queries")
    void usersEnrichesOrganizationIdentityLabelsInBatch() {
        var orgEmployeeRepo = mock(com.carbon.carbondet.repository.OrganizationEmployeeRepository.class);
        var orgRepo = mock(com.carbon.carbondet.repository.OrganizationRepository.class);
        adminService.setOrganizationEmployeeRepository(orgEmployeeRepo);
        adminService.setOrganizationRepository(orgRepo);

        User orgAccount = new User();
        orgAccount.setId(56L);
        orgAccount.setName("ZENTRIQ HQ");
        orgAccount.setEmail("hq@zentriq.com");
        orgAccount.setRole(Role.USER);
        orgAccount.setActive(true);

        User empUser = new User();
        empUser.setId(29L);
        empUser.setName("Aarav Emp");
        empUser.setEmail("aarav@zentriq.com");
        empUser.setRole(Role.USER);
        empUser.setActive(true);

        User individualUser = new User();
        individualUser.setId(21L);
        individualUser.setName("Meera Solo");
        individualUser.setEmail("meera@example.com");
        individualUser.setRole(Role.USER);
        individualUser.setActive(true);

        com.carbon.carbondet.entity.Organization zentriq = new com.carbon.carbondet.entity.Organization();
        zentriq.setId(10L);
        zentriq.setOrganizationName("ZENTRIQ");
        zentriq.setEmail("hq@zentriq.com");

        com.carbon.carbondet.entity.OrganizationEmployee empLink = new com.carbon.carbondet.entity.OrganizationEmployee();
        empLink.setOrganization(zentriq);
        empLink.setUser(empUser);

        var pageable = org.springframework.data.domain.PageRequest.of(0, 15);
        var page = new org.springframework.data.domain.PageImpl<>(List.of(orgAccount, empUser, individualUser), pageable, 3);
        when(userRepository.searchAdminUsers("", null, null, pageable)).thenReturn(page);
        when(orgEmployeeRepo.findAllByUserIdInWithOrganization(List.of(56L, 29L, 21L))).thenReturn(List.of(empLink));
        when(orgRepo.findAllByEmailInIgnoreCase(List.of("hq@zentriq.com", "aarav@zentriq.com", "meera@example.com")))
                .thenReturn(List.of(zentriq));
        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(anyLong())).thenReturn(List.of());

        var result = adminService.users("", null, null, pageable);

        assertThat(result.getContent()).hasSize(3);
        assertThat(result.getContent().get(0).accountType()).isEqualTo("ORGANIZATION");
        assertThat(result.getContent().get(0).organizationName()).isEqualTo("ZENTRIQ");
        assertThat(result.getContent().get(1).accountType()).isEqualTo("EMPLOYEE");
        assertThat(result.getContent().get(1).organizationName()).isEqualTo("ZENTRIQ");
        assertThat(result.getContent().get(2).accountType()).isEqualTo("INDIVIDUAL");
        assertThat(result.getContent().get(2).organizationName()).isNull();

        verify(orgEmployeeRepo, times(1)).findAllByUserIdInWithOrganization(anyList());
        verify(orgRepo, times(1)).findAllByEmailInIgnoreCase(anyList());
    }

    @Test
    @DisplayName("updateUser throws CONFLICT when new email is already in use by another user")
    void updateUserThrowsConflictOnDuplicateEmail() {
        User user = new User();
        user.setId(9L);
        user.setName("Existing User");
        user.setEmail("user9@example.com");

        when(userRepository.findById(9L)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("taken@example.com", 9L)).thenReturn(true);

        AdminUserUpdateRequest request = new AdminUserUpdateRequest("Existing User", "taken@example.com", null);

        assertThatThrownBy(() -> adminService.updateUser(9L, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateUser throws BAD_REQUEST when new password is too short")
    void updateUserThrowsBadRequestOnShortPassword() {
        User user = new User();
        user.setId(10L);
        user.setEmail("user10@example.com");

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("user10@example.com", 10L)).thenReturn(false);

        AdminUserUpdateRequest request = new AdminUserUpdateRequest("Name", "user10@example.com", "123");

        assertThatThrownBy(() -> adminService.updateUser(10L, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userRepository, never()).save(any());
    }
}
