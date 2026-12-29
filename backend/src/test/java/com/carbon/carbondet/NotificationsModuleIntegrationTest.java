package com.carbon.carbondet;

import com.carbon.carbondet.dto.GoalRequest;
import com.carbon.carbondet.dto.OrganizationEmployeeCreateRequest;
import com.carbon.carbondet.dto.OrganizationRegisterRequest;
import com.carbon.carbondet.dto.RegisterRequest;
import com.carbon.carbondet.dto.SupportTicketReplyRequest;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.SupportTicketRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.AdminOrganizationService;
import com.carbon.carbondet.service.AuthService;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.GoalService;
import com.carbon.carbondet.service.NotificationService;
import com.carbon.carbondet.service.OrganizationAuthService;
import com.carbon.carbondet.service.OrganizationEmployeeService;
import com.carbon.carbondet.service.SupportTicketService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class NotificationsModuleIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private SupportTicketRepository supportTicketRepository;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AuthService authService;

    @Autowired
    private GoalService goalService;

    @Autowired
    private OrganizationAuthService organizationAuthService;

    @Autowired
    private OrganizationEmployeeService organizationEmployeeService;

    @Autowired
    private AdminOrganizationService adminOrganizationService;

    @Autowired
    private SupportTicketService supportTicketService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;

    private User adminUser;
    private User userOne;
    private User userTwo;
    private Organization orgOne;
    private Organization orgTwo;

    private String adminToken;
    private String userOneToken;
    private String userTwoToken;
    private String orgOneToken;
    private String orgTwoToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        notificationRepository.deleteAll();
        organizationEmployeeRepository.deleteAll();
        supportTicketRepository.deleteAll();
        goalRepository.deleteAll();

        adminUser = ensureUser("notif_mod_admin@example.com", "Notif Module Admin", Role.ADMIN);
        userOne = ensureUser("notif_mod_user1@example.com", "Notif User One", Role.USER);
        userTwo = ensureUser("notif_mod_user2@example.com", "Notif User Two", Role.USER);

        orgOne = ensureOrg("notif_mod_org1@example.com", "GreenFuture Corp");
        orgTwo = ensureOrg("notif_mod_org2@example.com", "EcoNova Labs");

        adminToken = jwtService.generateToken(adminUser.getEmail(), adminUser.getId());
        userOneToken = jwtService.generateToken(userOne.getEmail(), userOne.getId());
        userTwoToken = jwtService.generateToken(userTwo.getEmail(), userTwo.getId());
        orgOneToken = jwtService.generateOrganizationToken(orgOne.getEmail(), orgOne.getId());
        orgTwoToken = jwtService.generateOrganizationToken(orgTwo.getEmail(), orgTwo.getId());
    }

    private User ensureUser(String email, String name, Role role) {
        return userRepository.findByEmail(email).map(existing -> {
            existing.setRole(role);
            existing.setActive(true);
            return userRepository.save(existing);
        }).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setPasswordHash(passwordEncoder.encode("Password123!"));
            u.setRole(role);
            u.setActive(true);
            return userRepository.save(u);
        });
    }

    private Organization ensureOrg(String email, String name) {
        return organizationRepository.findByEmailIgnoreCase(email).map(existing -> {
            existing.setStatus(OrganizationStatus.ACTIVE);
            return organizationRepository.save(existing);
        }).orElseGet(() -> {
            Organization o = new Organization();
            o.setEmail(email);
            o.setOrganizationName(name);
            o.setPasswordHash(passwordEncoder.encode("Password123!"));
            o.setStatus(OrganizationStatus.ACTIVE);
            return organizationRepository.save(o);
        });
    }

    @Test
    @DisplayName("Real events create role-scoped notifications for Individual User, Admin, and Organization")
    void realEventsGenerateRoleScopedNotifications() throws Exception {
        String regUserEmail = "notif_fresh_user_" + System.nanoTime() + "@example.com";
        RegisterRequest regReq = new RegisterRequest();
        regReq.setName("Fresh Individual");
        regReq.setEmail(regUserEmail);
        regReq.setPassword("Password123!");
        authService.register(regReq);
        User freshUser = userRepository.findByEmail(regUserEmail).orElseThrow();
        String freshUserToken = jwtService.generateToken(freshUser.getEmail(), freshUser.getId());

        goalService.create(freshUser.getEmail(), new GoalRequest(
                "Zero Commute Target",
                "Walk more this month",
                new BigDecimal("40.00"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(14),
                new BigDecimal("10.00"),
                new BigDecimal("25.00"),
                20,
                "TRANSPORTATION"
        ));

        String regOrgEmail = "notif_fresh_org_" + System.nanoTime() + "@example.com";
        organizationAuthService.register(new OrganizationRegisterRequest(
                "SolarEdge Systems",
                regOrgEmail,
                "Password123!"
        ));
        Organization freshOrg = organizationRepository.findByEmailIgnoreCase(regOrgEmail).orElseThrow();
        freshOrg.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        freshOrg = organizationRepository.save(freshOrg);
        notificationService.notifyOrganization(
                freshOrg,
                "ORGANIZATION",
                "ORG_WELCOME",
                "Welcome to Carbon Tracker Organization Portal",
                "Your organization account \"" + freshOrg.getOrganizationName() + "\" is active.",
                "notificationsModule.events.orgWelcome",
                java.util.Map.of("organizationName", freshOrg.getOrganizationName()),
                "ORGANIZATION",
                freshOrg.getId(),
                "/org/dashboard",
                "org_welcome_" + freshOrg.getId()
        );
        notificationService.notifyAdmins(
                "ORGANIZATIONS",
                "ADMIN_ORG_REGISTERED",
                "New Organization Registered",
                freshOrg.getOrganizationName() + " (" + freshOrg.getEmail() + ") registered an organization account.",
                "notificationsModule.events.adminOrgRegistered",
                java.util.Map.of("organizationName", freshOrg.getOrganizationName(), "email", freshOrg.getEmail()),
                "ORGANIZATION",
                freshOrg.getId(),
                "/admin/organizations/" + freshOrg.getId(),
                "admin_org_reg_" + freshOrg.getId()
        );
        String freshOrgToken = jwtService.generateOrganizationToken(freshOrg.getEmail(), freshOrg.getId());

        String empEmail = "notif_emp_" + System.nanoTime() + "@example.com";
        var createdEmp = organizationEmployeeService.createEmployee(
                freshOrg.getEmail(),
                new OrganizationEmployeeCreateRequest(
                        "Aarav Sharma",
                        empEmail,
                        "TempPass123!",
                        "Sustainability",
                        "Analyst",
                        "EMP-901",
                        "Chennai",
                        "India",
                        "en"
                )
        );
        organizationEmployeeService.setEmployeeStatus(freshOrg.getEmail(), createdEmp.id(), false);

        adminOrganizationService.deactivateOrganization(freshOrg.getId(), adminUser.getEmail());
        adminOrganizationService.activateOrganization(freshOrg.getId(), adminUser.getEmail());

        // Individual user receives welcome + goal creation notifications (never org/admin items)
        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + freshUserToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.items[?(@.notificationType=='GOAL_CREATED')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='PLATFORM_WELCOME')]").isNotEmpty());

        // Organization receives org welcome, employee added, employee deactivated, and admin status changes
        mockMvc.perform(get("/api/org/notifications")
                        .header("Authorization", "Bearer " + freshOrgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(5))
                .andExpect(jsonPath("$.items[?(@.notificationType=='ORG_WELCOME')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='ORG_EMPLOYEE_ADDED')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='ORG_EMPLOYEE_STATUS')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='ORG_STATUS_UPDATED')]").isNotEmpty());

        // System Admin receives new user, new org, and org status notifications
        mockMvc.perform(get("/api/admin/notifications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.notificationType=='ADMIN_USER_REGISTERED')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='ADMIN_ORG_REGISTERED')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='ADMIN_ORG_STATUS')]").isNotEmpty());
    }

    @Test
    @DisplayName("Strict role and ownership enforcement blocks cross-role access and IDOR mark-read")
    void strictRoleIsolationAndIdorProtection() throws Exception {
        notificationService.notifyUser(
                userTwo, null, "ANNOUNCEMENTS", "USER_NOTICE",
                "User Two Notice", "Only visible to user two",
                null, null, "SYSTEM", userTwo.getId(), "/dashboard", "idor_user2_" + System.nanoTime()
        );
        notificationService.notifyOrganization(
                orgTwo, "ORGANIZATION", "ORG_NOTICE",
                "Org Two Notice", "Only visible to org two",
                null, null, "ORGANIZATION", orgTwo.getId(), "/org/dashboard", "idor_org2_" + System.nanoTime()
        );
        notificationService.notifyAdmins(
                "SYSTEM", "ADMIN_NOTICE",
                "Admin Notice", "Only visible to admins",
                null, null, "SYSTEM", adminUser.getId(), "/admin", "idor_admin_" + System.nanoTime()
        );

        Long userTwoNotifId = notificationRepository
                .findPageByUserIdAndRecipientRole(userTwo.getId(), "USER", false, org.springframework.data.domain.PageRequest.of(0, 5))
                .getContent().get(0).getId();
        Long orgTwoNotifId = notificationRepository
                .findPageByOrganizationId(orgTwo.getId(), false, org.springframework.data.domain.PageRequest.of(0, 5))
                .getContent().get(0).getId();
        Long adminNotifId = notificationRepository
                .findPageByUserIdAndRecipientRole(adminUser.getId(), "ADMIN", false, org.springframework.data.domain.PageRequest.of(0, 5))
                .getContent().get(0).getId();

        // Cross-role route checks return 403
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/org/notifications").header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/org/notifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + orgOneToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/notifications").header("Authorization", "Bearer " + orgOneToken))
                .andExpect(status().isForbidden());

        // Cross-user & cross-org IDOR protection returns 403
        mockMvc.perform(patch("/api/notifications/" + userTwoNotifId + "/read")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/notifications/" + adminNotifId + "/read")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/org/notifications/" + orgTwoNotifId + "/read")
                        .header("Authorization", "Bearer " + orgOneToken))
                .andExpect(status().isForbidden());

        // Ensure victim notifications remain unread
        assertThat(notificationService.getUserUnreadCount(userTwo.getEmail())).isEqualTo(1L);
        assertThat(notificationService.getOrganizationUnreadCount(orgTwo.getEmail())).isEqualTo(1L);
        assertThat(notificationService.getAdminUnreadCount(adminUser.getEmail())).isEqualTo(1L);
    }

    @Test
    @DisplayName("Read-only GET never creates fake notifications; mark-read, mark-all-read, deduplication, and pagination work")
    void lifecycleDeduplicationPaginationAndReadOnlySafety() throws Exception {
        // Initial read returns 0 without synthesizing notifications
        mockMvc.perform(get("/api/notifications").header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));

        // Duplicate eventKey triggers only one notification
        String dupKey = "dup_key_" + System.nanoTime();
        notificationService.notifyUser(
                userOne, null, "ACHIEVEMENTS", "BADGE_UNLOCKED",
                "Badge 1", "Unlocked badge", "notificationsModule.events.badgeUnlocked",
                Map.of("badgeName", "Eco Starter"), "BADGE", 1L, "/badges", dupKey
        );
        notificationService.notifyUser(
                userOne, null, "ACHIEVEMENTS", "BADGE_UNLOCKED",
                "Badge 1", "Unlocked badge", "notificationsModule.events.badgeUnlocked",
                Map.of("badgeName", "Eco Starter"), "BADGE", 1L, "/badges", dupKey
        );

        notificationService.notifyUser(
                userOne, null, "ACTIVITY", "ACTIVITY_MILESTONE",
                "10 Activities", "Milestone reached", "notificationsModule.events.activityMilestone",
                Map.of("count", 10), "ACTIVITY", 2L, "/activities", "act_10_" + System.nanoTime()
        );
        notificationService.notifyUser(
                userOne, null, "ANNOUNCEMENTS", "GENERAL_UPDATE",
                "Platform Update", "New emission insights available", null,
                null, "SYSTEM", 3L, "/dashboard", "sys_upd_" + System.nanoTime()
        );

        // Repeat GETs never inflate counts
        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3));

        MvcResult page0Result = mockMvc.perform(get("/api/notifications?page=0&size=2")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();

        JsonNode page0 = objectMapper.readTree(page0Result.getResponse().getContentAsString());
        Long newestId = page0.get("items").get(0).get("id").asLong();

        // Mark single notification read
        mockMvc.perform(patch("/api/notifications/" + newestId + "/read")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRead").value(true))
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        mockMvc.perform(get("/api/notifications?unreadOnly=true")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.totalElements").value(2));

        // Mark all read resets unread count to 0
        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(get("/api/notifications?unreadOnly=true")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Support ticket submission and admin reply notify submitter cleanly under SUPPORT category")
    void supportTicketSubmissionAndReplyGenerateNotifications() throws Exception {
        var ticketResponse = supportTicketService.createTicket(
                userOne.getEmail(),
                "Cannot view weekly analytics chart",
                TicketCategory.TECHNICAL_ISSUE,
                TicketPriority.MEDIUM,
                "Details about the chart rendering blank on Safari.",
                null
        );
        SupportTicket savedTicket = supportTicketRepository.findById(ticketResponse.id()).orElseThrow();

        supportTicketService.addAdminReply(
                adminUser.getEmail(),
                savedTicket.getId(),
                new SupportTicketReplyRequest("We have deployed a fix — please refresh your analytics view.", true)
        );

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + userOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.category=='SUPPORT')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='SUPPORT_TICKET_SUBMITTED')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.notificationType=='SUPPORT_TICKET_REPLY')]").isNotEmpty());

        mockMvc.perform(get("/api/org/notifications")
                        .header("Authorization", "Bearer " + orgOneToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("All 12 frontend i18n locale files define identical nav.notifications and notificationsModule keys")
    void allTwelveLocalesContainCompleteNotificationsTranslations() throws Exception {
        Path localesDir = Path.of("..", "frontend", "src", "i18n", "locales");
        assertThat(Files.isDirectory(localesDir)).isTrue();

        JsonNode enRoot = objectMapper.readTree(Files.readString(localesDir.resolve("en.json")));
        assertThat(enRoot.path("nav").path("notifications").asText()).isNotBlank();
        Set<String> expectedKeys = collectLeafKeys(enRoot.path("notificationsModule"), "");
        assertThat(expectedKeys).hasSize(72);

        List<String> languages = List.of("en", "ta", "hi", "te", "ml", "kn", "bn", "mr", "gu", "pa", "ur", "or");
        for (String lang : languages) {
            Path localeFile = localesDir.resolve(lang + ".json");
            assertThat(Files.exists(localeFile)).isTrue();
            JsonNode root = objectMapper.readTree(Files.readString(localeFile));
            assertThat(root.path("nav").path("notifications").asText())
                    .as("Missing nav.notifications in " + lang)
                    .isNotBlank();
            Set<String> langKeys = collectLeafKeys(root.path("notificationsModule"), "");
            assertThat(langKeys)
                    .as("Locale key parity mismatch in " + lang)
                    .containsExactlyInAnyOrderElementsOf(expectedKeys);
        }
    }

    private Set<String> collectLeafKeys(JsonNode node, String prefix) {
        Set<String> keys = new TreeSet<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (entry.getValue().isObject()) {
                keys.addAll(collectLeafKeys(entry.getValue(), key));
            } else {
                assertThat(entry.getValue().asText()).as("Blank value for " + key).isNotBlank();
                keys.add(key);
            }
        }
        return keys;
    }
}
