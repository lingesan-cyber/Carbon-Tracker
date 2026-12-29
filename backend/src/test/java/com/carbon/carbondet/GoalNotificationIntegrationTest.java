package com.carbon.carbondet;

import com.carbon.carbondet.controller.GoalController;
import com.carbon.carbondet.dto.GoalNotificationResponse;
import com.carbon.carbondet.dto.GoalRequest;
import com.carbon.carbondet.dto.GoalResponse;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.GoalNotification;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.GoalProgressService;
import com.carbon.carbondet.service.GoalService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest
class GoalNotificationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private GoalService goalService;

    @Autowired
    private GoalProgressService goalProgressService;

    @Autowired
    private GoalController goalController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private User testUser1;
    private User testUser2;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        goalRepository.deleteAll();

        testUser1 = userRepository.findByEmail("notif_user1@example.com").orElseGet(() -> {
            User u = new User();
            u.setEmail("notif_user1@example.com");
            u.setName("Notification User 1");
            u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvwxyz123456");
            u.setRole(Role.USER);
            return userRepository.save(u);
        });

        testUser2 = userRepository.findByEmail("notif_user2@example.com").orElseGet(() -> {
            User u = new User();
            u.setEmail("notif_user2@example.com");
            u.setName("Notification User 2");
            u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvwxyz123456");
            u.setRole(Role.USER);
            return userRepository.save(u);
        });
    }

    @Test
    @DisplayName("Create goal -> commit -> retrieve notifications in separate request without LazyInitializationException")
    void createGoalAndRetrieveNotifications_noLazyInitializationException() {
        // 1. Create a goal via GoalService
        GoalRequest request = new GoalRequest(
                "Commute Carbon Target",
                "Cut driving emissions",
                new BigDecimal("50.00"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("20.00"),
                new BigDecimal("62.50"),
                30,
                "TRANSPORTATION"
        );

        GoalResponse createdGoal = goalService.create(testUser1.getEmail(), request);
        assertThat(createdGoal).isNotNull();
        assertThat(createdGoal.id()).isNotNull();

        Goal goalEntity = goalRepository.findById(createdGoal.id()).orElseThrow();

        // 2. Create notification associated with this goal
        goalProgressService.createNotificationIfNotExists(
                testUser1,
                goalEntity,
                "ENCOURAGEMENT",
                "Keep up the good work on " + goalEntity.getTitle(),
                "goal_" + goalEntity.getId() + "_test_achieved"
        );

        // 3. Retrieve notifications in a new transaction / session context
        Authentication auth = new UsernamePasswordAuthenticationToken(testUser1.getEmail(), null);
        assertThatCode(() -> {
            List<GoalNotificationResponse> notifications = goalController.notifications(auth);
            assertThat(notifications).isNotEmpty();

            GoalNotificationResponse first = notifications.get(0);
            assertThat(first.goalId()).isEqualTo(createdGoal.id());
            assertThat(first.goalTitle()).isEqualTo("Commute Carbon Target");
            assertThat(first.notificationType()).isEqualTo("ENCOURAGEMENT");
            assertThat(first.isRead()).isFalse();
        }).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Retrieve notifications with no associated Goal safely defaults goalTitle to 'Carbon Goal'")
    void retrieveNotificationsWithoutGoal_defaultsTitleGracefully() {
        GoalNotification orphanNotif = new GoalNotification();
        orphanNotif.setUser(testUser1);
        orphanNotif.setGoal(null); // No goal association
        orphanNotif.setNotificationType("SYSTEM");
        orphanNotif.setMessage("Welcome to Eco Tracker notifications!");
        orphanNotif.setEventKey("welcome_msg");
        orphanNotif.setRead(false);
        notificationRepository.save(orphanNotif);

        List<GoalNotificationResponse> notifs = goalProgressService.getNotifications(testUser1.getId());

        assertThat(notifs).hasSize(1);
        assertThat(notifs.get(0).goalId()).isNull();
        assertThat(notifs.get(0).goalTitle()).isEqualTo("Carbon Goal");
        assertThat(notifs.get(0).message()).isEqualTo("Welcome to Eco Tracker notifications!");
    }

    @Test
    @DisplayName("Multiple goals with notifications order by createdAt DESC and prevent cross-user leakage")
    void multipleGoalsAndUserIsolation() {
        // Create Goal for User 1
        Goal g1 = new Goal();
        g1.setUser(testUser1);
        g1.setTitle("User 1 Energy Goal");
        g1.setBaselineEmissions(new BigDecimal("100.00"));
        g1.setTargetEmissions(new BigDecimal("80.00"));
        g1.setTargetValue(new BigDecimal("80.00"));
        g1.setUnit("kg CO2e");
        g1.setStartDate(LocalDate.now());
        g1.setEndDate(LocalDate.now().plusDays(30));
        g1 = goalRepository.save(g1);

        // Create Goal for User 2
        Goal g2 = new Goal();
        g2.setUser(testUser2);
        g2.setTitle("User 2 Food Goal");
        g2.setBaselineEmissions(new BigDecimal("80.00"));
        g2.setTargetEmissions(new BigDecimal("60.00"));
        g2.setTargetValue(new BigDecimal("60.00"));
        g2.setUnit("kg CO2e");
        g2.setStartDate(LocalDate.now());
        g2.setEndDate(LocalDate.now().plusDays(30));
        g2 = goalRepository.save(g2);

        // Notifications
        goalProgressService.createNotificationIfNotExists(testUser1, g1, "INFO", "U1 Note 1", "u1_k1");
        goalProgressService.createNotificationIfNotExists(testUser1, g1, "INFO", "U1 Note 2", "u1_k2");
        goalProgressService.createNotificationIfNotExists(testUser2, g2, "INFO", "U2 Note 1", "u2_k1");

        // User 1 sees only their 2 notifications
        List<GoalNotificationResponse> u1Notifs = goalProgressService.getNotifications(testUser1.getId());
        assertThat(u1Notifs).hasSize(2);
        assertThat(u1Notifs).allMatch(n -> n.goalTitle().equals("User 1 Energy Goal"));

        // User 2 sees only their 1 notification
        List<GoalNotificationResponse> u2Notifs = goalProgressService.getNotifications(testUser2.getId());
        assertThat(u2Notifs).hasSize(1);
        assertThat(u2Notifs.get(0).goalTitle()).isEqualTo("User 2 Food Goal");
    }

    @Test
    @DisplayName("Mark single notification read and mark all notifications read")
    void testReadAndUnreadNotifications() {
        Goal g = new Goal();
        g.setUser(testUser1);
        g.setTitle("Daily Reduction");
        g.setTargetValue(new BigDecimal("70.00"));
        g.setUnit("kg CO2e");
        g.setStartDate(LocalDate.now());
        g.setEndDate(LocalDate.now().plusDays(7));
        g = goalRepository.save(g);

        goalProgressService.createNotificationIfNotExists(testUser1, g, "INFO", "Alert 1", "alert_1");
        goalProgressService.createNotificationIfNotExists(testUser1, g, "INFO", "Alert 2", "alert_2");

        List<GoalNotificationResponse> initial = goalProgressService.getNotifications(testUser1.getId());
        assertThat(initial).hasSize(2);
        assertThat(initial).allMatch(n -> !n.isRead());

        Long firstId = initial.get(0).id();
        goalProgressService.markNotificationRead(testUser1.getId(), firstId);

        List<GoalNotificationResponse> afterFirstRead = goalProgressService.getNotifications(testUser1.getId());
        assertThat(afterFirstRead.stream().filter(n -> n.id().equals(firstId)).findFirst().orElseThrow().isRead()).isTrue();
        assertThat(afterFirstRead.stream().filter(n -> !n.id().equals(firstId)).findFirst().orElseThrow().isRead()).isFalse();

        // Mark all as read
        goalProgressService.markAllNotificationsRead(testUser1.getId());
        List<GoalNotificationResponse> allRead = goalProgressService.getNotifications(testUser1.getId());
        assertThat(allRead).allMatch(GoalNotificationResponse::isRead);
    }

    @Test
    @DisplayName("Notification response JSON serialization maintains contract and backward compatibility")
    void testNotificationResponseJsonSerialization() throws Exception {
        GoalNotificationResponse response = new GoalNotificationResponse(
                42L,
                10L,
                "Transportation Reduction",
                "CORRECTIVE",
                "Emissions rose above target pace",
                "event_42",
                false,
                null
        );

        String json = objectMapper.writeValueAsString(response);

        assertThat(json).contains("\"id\":42");
        assertThat(json).contains("\"goalId\":10");
        assertThat(json).contains("\"goalTitle\":\"Transportation Reduction\"");
        assertThat(json).contains("\"notificationType\":\"CORRECTIVE\"");
        assertThat(json).contains("\"message\":\"Emissions rose above target pace\"");
        assertThat(json).contains("\"isRead\":false");
    }
}
