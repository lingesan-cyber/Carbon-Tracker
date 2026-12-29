package com.carbon.carbondet;

import com.carbon.carbondet.dto.GoalNotificationResponse;
import com.carbon.carbondet.dto.SupportTicketCreateRequest;
import com.carbon.carbondet.dto.SupportTicketReplyRequest;
import com.carbon.carbondet.dto.SupportTicketStatusUpdateRequest;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.SupportTicketRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.EmailService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import jakarta.servlet.Filter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class SupportTicketIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SupportTicketRepository ticketRepository;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private User userA;
    private User userB;
    private User adminUser;
    private String tokenUserA;
    private String tokenUserB;
    private String tokenAdmin;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        notificationRepository.deleteAll();
        ticketRepository.deleteAll();

        userA = getOrCreateUser("support_user_a@example.com", "Support User A", Role.USER);
        userB = getOrCreateUser("support_user_b@example.com", "Support User B", Role.USER);
        adminUser = getOrCreateUser("support_admin@example.com", "Support Admin", Role.ADMIN);

        tokenUserA = jwtService.generateToken(userA.getEmail(), userA.getId());
        tokenUserB = jwtService.generateToken(userB.getEmail(), userB.getId());
        tokenAdmin = jwtService.generateToken(adminUser.getEmail(), adminUser.getId());
    }

    private User getOrCreateUser(String email, String name, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvwxyz123456");
            u.setRole(role);
            u.setActive(true);
            return userRepository.save(u);
        });
    }

    @Test
    @DisplayName("Full End-to-End User -> Admin -> User Notification workflow with attachment and email")
    void fullSupportTicketWorkflow() throws Exception {
        // 1. User A submits a bug report with multipart attachment
        MockMultipartFile attachment = new MockMultipartFile(
                "attachment",
                "screenshot.png",
                "image/png",
                "fake-png-bytes".getBytes(StandardCharsets.UTF_8)
        );

        MvcResult createResult = mockMvc.perform(multipart("/api/support/tickets")
                        .file(attachment)
                        .param("subject", "Chart tooltip clipping on mobile")
                        .param("category", TicketCategory.DASHBOARD_ANALYTICS.name())
                        .param("priority", TicketPriority.HIGH.name())
                        .param("description", "When viewing dashboard chart on mobile viewport, tooltip overflows.")
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketNumber").isNotEmpty())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.hasAttachment").value(true))
                .andExpect(jsonPath("$.attachmentName").value("screenshot.png"))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long ticketId = createdJson.get("id").asLong();
        String ticketNumber = createdJson.get("ticketNumber").asText();
        assertThat(ticketNumber).startsWith("CT-");

        // 2. Verify Admin received in-app notification for the new ticket
        List<GoalNotificationResponse> adminNotifs = notificationRepository.findNotificationResponsesByUserId(adminUser.getId());
        assertThat(adminNotifs).anyMatch(n ->
                "SUPPORT_TICKET_CREATED".equals(n.notificationType())
                        && n.message().contains(ticketNumber)
        );

        // 3. Verify User A sees the ticket in My Support Tickets and can download attachment
        mockMvc.perform(get("/api/support/tickets/my")
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticketNumber").value(ticketNumber));

        mockMvc.perform(get("/api/support/tickets/" + ticketId + "/attachment")
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes("fake-png-bytes".getBytes(StandardCharsets.UTF_8)));

        // 4. Admin checks statistics & filters all tickets
        mockMvc.perform(get("/api/admin/support/tickets/statistics")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets").value(1))
                .andExpect(jsonPath("$.openTickets").value(1))
                .andExpect(jsonPath("$.highPriorityTickets").value(1));

        mockMvc.perform(get("/api/admin/support/tickets")
                        .param("search", ticketNumber)
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].userEmail").value("support_user_a@example.com"));

        // 5. Admin marks In Progress & sends reply
        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.IN_PROGRESS, null, "Investigating chart CSS")))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(post("/api/admin/support/tickets/" + ticketId + "/reply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketReplyRequest("We have reproduced this and are deploying a responsive fix.", false)))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replies[0].senderRole").value("ADMIN"));

        // 6. Admin marks Resolved with resolution message
        String resolutionMsg = "Fixed tooltip positioning in mobile layout v2.4. Please refresh your browser.";
        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.RESOLVED, resolutionMsg, null)))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionMessage").value(resolutionMsg))
                .andExpect(jsonPath("$.resolvedByName").value("Support Admin"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());

        // Verify resolution email triggered
        verify(emailService).sendSupportTicketResolvedEmail(
                eq("support_user_a@example.com"),
                eq("Support User A"),
                eq(ticketNumber),
                eq("Chart tooltip clipping on mobile"),
                eq(resolutionMsg)
        );

        // 7. User A receives in-app notification & sees RESOLVED status + resolution message
        List<GoalNotificationResponse> userNotifs = notificationRepository.findNotificationResponsesByUserId(userA.getId());
        assertThat(userNotifs).anyMatch(n ->
                "SUPPORT_TICKET_RESOLVED".equals(n.notificationType())
                        && n.message().contains(ticketNumber)
                        && "Customer Support".equals(n.goalTitle())
        );

        mockMvc.perform(get("/api/support/tickets/" + ticketId)
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionMessage").value(resolutionMsg))
                .andExpect(jsonPath("$.history.length()").value(3));

        SupportTicket persisted = ticketRepository.findById(ticketId).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(persisted.getResolvedBy().getId()).isEqualTo(adminUser.getId());
        assertThat(persisted.getResolvedAt()).isNotNull();
    }

    @Test
    @DisplayName("Security: Ownership isolation, non-admin blocked from admin routes, unauthenticated rejected")
    void securityAndAuthorizationChecks() throws Exception {
        // User A creates a ticket via JSON
        MvcResult res = mockMvc.perform(post("/api/support/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketCreateRequest(
                                        "Private Goal Question",
                                        TicketCategory.GOALS_ACHIEVEMENTS,
                                        TicketPriority.LOW,
                                        "Why is my badge still locked?"
                                )))
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isCreated())
                .andReturn();

        long ticketAId = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        // User B creates a separate ticket
        mockMvc.perform(post("/api/support/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketCreateRequest(
                                        "Language Request",
                                        TicketCategory.LANGUAGE_TRANSLATION,
                                        TicketPriority.MEDIUM,
                                        "Question about Tamil translation"
                                )))
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isCreated());

        // User B must NOT see User A's ticket in My Tickets
        mockMvc.perform(get("/api/support/tickets/my")
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].subject").value("Language Request"));

        // User B attempting to access User A's ticket directly -> 403 Forbidden
        mockMvc.perform(get("/api/support/tickets/" + ticketAId)
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/support/tickets/" + ticketAId + "/replies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SupportTicketReplyRequest("Snooping reply", false)))
                        .header("Authorization", "Bearer " + tokenUserB))
                .andExpect(status().isForbidden());

        // Non-admin USER attempting to access admin support APIs -> 403 Forbidden
        mockMvc.perform(get("/api/admin/support/tickets")
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/support/tickets/statistics")
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketAId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.RESOLVED, "Fake resolve", null)))
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isForbidden());

        // Unauthenticated requests -> 401 Unauthorized
        mockMvc.perform(get("/api/support/tickets/my"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Validation: Reject blank fields and disallowed attachment MIME types")
    void validationChecks() throws Exception {
        // Blank subject & description -> 400 Bad Request
        mockMvc.perform(post("/api/support/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketCreateRequest("", TicketCategory.OTHER, TicketPriority.LOW, "  ")))
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isBadRequest());

        // Disallowed executable attachment -> 400 Bad Request
        MockMultipartFile exeFile = new MockMultipartFile(
                "attachment",
                "malware.exe",
                "application/x-msdownload",
                "MZ".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/support/tickets")
                        .file(exeFile)
                        .param("subject", "Test upload")
                        .param("category", TicketCategory.OTHER.name())
                        .param("priority", TicketPriority.LOW.name())
                        .param("description", "Trying invalid attachment")
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isBadRequest());
    }
}
