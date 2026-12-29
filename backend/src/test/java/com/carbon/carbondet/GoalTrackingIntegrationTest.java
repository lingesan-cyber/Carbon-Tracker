package com.carbon.carbondet;

import com.carbon.carbondet.dto.ActivityRequest;
import com.carbon.carbondet.dto.GoalRequest;
import com.carbon.carbondet.dto.GoalResponse;
import com.carbon.carbondet.dto.WeeklyGoalProgressResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.EmissionFactor;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.EmissionFactorRepository;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.repository.WeeklyGoalProgressRepository;
import com.carbon.carbondet.service.ActivityService;
import com.carbon.carbondet.service.GoalProgressService;
import com.carbon.carbondet.service.GoalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class GoalTrackingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ActivityService activityService;

    @Autowired
    private GoalService goalService;

    @Autowired
    private GoalProgressService goalProgressService;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EmissionFactorRepository emissionFactorRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private WeeklyGoalProgressRepository weeklyGoalProgressRepository;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User testUser;
    private EmissionFactor activeFactor;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        weeklyGoalProgressRepository.deleteAll();
        goalRepository.deleteAll();
        activityLogRepository.deleteAll();

        testUser = userRepository.findByEmail("goal-tracking@example.com").orElseGet(() -> {
            User u = new User();
            u.setEmail("goal-tracking@example.com");
            u.setName("Goal Tracking User");
            u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvwxyz123456");
            u.setRole(Role.USER);
            u.setActive(true);
            return userRepository.save(u);
        });

        activeFactor = emissionFactorRepository.findAllByIsActiveTrueOrderByCategoryAscActivityTypeAsc()
                .stream()
                .findFirst()
                .orElseThrow();
    }

    private BigDecimal quantityForCo2e(BigDecimal desiredKg) {
        return desiredKg.divide(activeFactor.getKgCo2ePerUnit(), 4, RoundingMode.HALF_UP);
    }

    private void logActivity(BigDecimal desiredKg, LocalDate date) {
        activityService.create(testUser.getEmail(), new ActivityRequest(
                activeFactor.getId(),
                activeFactor.getCategory(),
                activeFactor.getActivityType(),
                quantityForCo2e(desiredKg),
                activeFactor.getUnit(),
                date
        ));
    }

    @Test
    @DisplayName("Test 1: Newly created goal after 22.3 kg historical emissions starts with 0 progress and neutral INSUFFICIENT_DATA status")
    void test1_newGoalDoesNotCountHistoricalEmissionsOrShowOffTrack() throws Exception {
        // User has already logged 22.3 kg CO2e earlier today
        logActivity(new BigDecimal("22.30"), LocalDate.now());
        Thread.sleep(20);

        GoalResponse created = goalService.create(testUser.getEmail(), new GoalRequest(
                "Reduce Footprint 31%",
                "Reduce emissions vs baseline",
                new BigDecimal("15.40"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("31.0"),
                new BigDecimal("22.30"),
                30,
                null
        ));

        assertThat(created.baselineEmissions()).isEqualByComparingTo(new BigDecimal("22.30"));
        assertThat(created.targetEmissions()).isEqualByComparingTo(new BigDecimal("15.39"));
        assertThat(created.hasActivityData()).isFalse();
        assertThat(created.currentEmissions()).isNull();
        assertThat(created.progressPercent()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(created.predictionStatus()).isEqualTo("INSUFFICIENT_DATA");
        assertThat(created.status()).isEqualTo("ACTIVE");

        Goal persisted = goalRepository.findById(created.id()).orElseThrow();
        assertThat(persisted.getStartedAt()).isNotNull();
        assertThat(persisted.getPredictionStatus()).isNotEqualTo("OFF_TRACK");
    }

    @Test
    @DisplayName("Test 2: Future activities logged after goal creation contribute exclusively to goal-period progress")
    void test2_onlyPostCreationActivitiesContributeToProgress() throws Exception {
        logActivity(new BigDecimal("22.30"), LocalDate.now());
        Thread.sleep(20);

        GoalResponse created = goalService.create(testUser.getEmail(), new GoalRequest(
                "Daily Travel Reduction",
                "Track post-goal activities",
                new BigDecimal("15.40"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(1),
                new BigDecimal("31.0"),
                new BigDecimal("22.30"),
                1,
                null
        ));
        Thread.sleep(20);

        // Log 18.85 kg AFTER goal creation (historical 22.30 must NOT be added -> would have been 41.15 otherwise)
        logActivity(new BigDecimal("18.85"), LocalDate.now());

        GoalResponse refreshed = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(created.id()))
                .findFirst()
                .orElseThrow();

        assertThat(refreshed.hasActivityData()).isTrue();
        assertThat(refreshed.currentEmissions()).isEqualByComparingTo(new BigDecimal("18.85"));

        // Verify weekly progress also excluded the 22.30 historical record
        List<WeeklyGoalProgressResponse> weekly = goalProgressService.getWeeklyProgress(created.id());
        assertThat(weekly).isNotEmpty();
        assertThat(weekly.get(0).actualEmission()).isEqualByComparingTo(new BigDecimal("18.85"));
    }

    @Test
    @DisplayName("Test 3: Logging post-creation activities meeting required reduction updates progress cleanly")
    void test3_successfulReductionUpdatesProgressAndStatus() throws Exception {
        logActivity(new BigDecimal("22.30"), LocalDate.now());
        Thread.sleep(20);

        GoalResponse created = goalService.create(testUser.getEmail(), new GoalRequest(
                "Achieve 31% Cut",
                "Successful reduction",
                new BigDecimal("15.40"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("31.0"),
                new BigDecimal("22.30"),
                30,
                null
        ));

        // Backdate start & startedAt by 5 days to simulate multi-day tracking window, leaving pre-goal historical log earlier
        OffsetDateTime startTs = OffsetDateTime.now().minusDays(5);
        jdbcTemplate.update(
                "UPDATE goals SET start_date = ?, started_at = ? WHERE id = ?",
                LocalDate.now().minusDays(5), Timestamp.from(startTs.toInstant()), created.id()
        );
        jdbcTemplate.update(
                "UPDATE activity_logs SET log_date = ?, created_at = ? WHERE user_id = ?",
                LocalDate.now().minusDays(6), Timestamp.from(startTs.minusDays(1).toInstant()), testUser.getId()
        );

        // Log 3 post-goal activities over elapsed 6 days totaling ~1.80 kg (~0.30 kg/day -> 9.00 kg 30d run-rate <= 15.39 target)
        for (int offset : new int[]{4, 2, 0}) {
            LocalDate d = LocalDate.now().minusDays(offset);
            logActivity(new BigDecimal("0.60"), d);
        }

        GoalResponse updated = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(created.id()))
                .findFirst()
                .orElseThrow();

        assertThat(updated.hasActivityData()).isTrue();
        assertThat(updated.currentEmissions()).isLessThanOrEqualTo(updated.targetEmissions());
        assertThat(updated.progressPercent()).isEqualByComparingTo(new BigDecimal("100.0"));
        assertThat(updated.predictionStatus()).isEqualTo("ON_TRACK");
        assertThat(updated.status()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("Test 4: OFF_TRACK appears only when sufficient post-creation progress data shows likely miss, without marking FAILED")
    void test4_offTrackRequiresSufficientPostCreationData() throws Exception {
        GoalResponse created = goalService.create(testUser.getEmail(), new GoalRequest(
                "Monthly Cut",
                "Trajectory test",
                new BigDecimal("15.40"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("31.0"),
                new BigDecimal("22.30"),
                30,
                null
        ));
        Thread.sleep(20);

        // On Day 1 with only 1 high emission activity -> still INSUFFICIENT_DATA, not OFF_TRACK
        logActivity(new BigDecimal("5.00"), LocalDate.now());
        GoalResponse dayOne = goalService.findAll(testUser.getEmail()).get(0);
        assertThat(dayOne.predictionStatus()).isEqualTo("INSUFFICIENT_DATA");
        assertThat(dayOne.status()).isEqualTo("ACTIVE");

        // Advance goal window to 5 elapsed days & ensure 3+ post-goal high-emission logs -> now OFF_TRACK, still ACTIVE
        OffsetDateTime startTs = OffsetDateTime.now().minusDays(5);
        jdbcTemplate.update(
                "UPDATE goals SET start_date = ?, started_at = ? WHERE id = ?",
                LocalDate.now().minusDays(5), Timestamp.from(startTs.toInstant()), created.id()
        );
        logActivity(new BigDecimal("4.00"), LocalDate.now().minusDays(2));
        logActivity(new BigDecimal("4.00"), LocalDate.now());

        GoalResponse daySix = goalService.findAll(testUser.getEmail()).get(0);
        assertThat(daySix.predictionStatus()).isEqualTo("OFF_TRACK");
        assertThat(daySix.status()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("Test 5: Unachieved goal within cumulative cap stays ACTIVE before deadline and becomes FAILED at/after deadline")
    void test5_failedStatusOccursOnlyAfterDeadline() throws Exception {
        GoalResponse created = goalService.create(testUser.getEmail(), new GoalRequest(
                "Deadline Check Goal",
                "Deadline transition",
                new BigDecimal("15.40"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("31.0"),
                new BigDecimal("22.30"),
                30,
                null
        ));
        Thread.sleep(20);

        // Cumulative 10.00 <= 15.39 target, so while deadline has not passed it remains ACTIVE
        logActivity(new BigDecimal("10.00"), LocalDate.now());
        GoalResponse beforeDeadline = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(created.id()))
                .findFirst()
                .orElseThrow();
        assertThat(beforeDeadline.status()).isEqualTo("ACTIVE");

        // Move window so deadline has passed with 10-day pace 30.00 kg > 15.39 target -> transitions to FAILED
        jdbcTemplate.update(
                "UPDATE goals SET start_date = ?, started_at = ?, end_date = ? WHERE id = ?",
                LocalDate.now().minusDays(10),
                Timestamp.from(OffsetDateTime.now().minusDays(10).toInstant()),
                LocalDate.now().minusDays(1),
                created.id()
        );
        jdbcTemplate.update(
                "UPDATE activity_logs SET log_date = ?, created_at = ? WHERE user_id = ?",
                LocalDate.now().minusDays(2),
                Timestamp.from(OffsetDateTime.now().minusDays(2).toInstant()),
                testUser.getId()
        );

        GoalResponse afterDeadline = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(created.id()))
                .findFirst()
                .orElseThrow();
        assertThat(afterDeadline.status()).isEqualTo("FAILED");
        assertThat(afterDeadline.predictionStatus()).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("Test 7: Scenario A - Achieving 1-day goal target early keeps ACTIVE until deadline, then COMPLETED at deadline")
    void test7_earlyTargetAchievementRemainsActiveUntilDeadlineThenCompletes() throws Exception {
        GoalResponse created = goalService.create(testUser.getEmail(), new GoalRequest(
                "1-Day Commute Saver",
                "Maintain under 12.5 kg",
                new BigDecimal("12.50"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(1),
                new BigDecimal("28.16"),
                new BigDecimal("17.40"),
                1,
                null
        ));
        Thread.sleep(20);

        // Log 12.00 kg before deadline (12.00 <= 12.50 target): must stay ACTIVE, NOT COMPLETED
        logActivity(new BigDecimal("12.00"), LocalDate.now());

        GoalResponse beforeDeadline = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(created.id()))
                .findFirst()
                .orElseThrow();
        assertThat(beforeDeadline.status()).isEqualTo("ACTIVE");
        assertThat(beforeDeadline.currentEmissions()).isEqualByComparingTo(new BigDecimal("12.00"));
        assertThat(goalRepository.findById(created.id()).orElseThrow().getCompletedAt()).isNull();

        // Advance to deadline (endDate == today) while remaining at 12.00 <= 12.50 -> COMPLETED
        jdbcTemplate.update(
                "UPDATE goals SET start_date = ?, started_at = ?, end_date = ? WHERE id = ?",
                LocalDate.now().minusDays(1),
                Timestamp.from(OffsetDateTime.now().minusDays(1).minusHours(1).toInstant()),
                LocalDate.now(),
                created.id()
        );

        GoalResponse atDeadline = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(created.id()))
                .findFirst()
                .orElseThrow();
        assertThat(atDeadline.status()).isEqualTo("COMPLETED");
        assertThat(atDeadline.predictionStatus()).isEqualTo("ACHIEVED");
        assertThat(goalRepository.findById(created.id()).orElseThrow().getCompletedAt()).isNotNull();
    }

    @Test
    @DisplayName("Test 8: Scenario B & C - Exceeding target before deadline or at deadline marks FAILED immediately")
    void test8_exceedingTargetBeforeOrAtDeadlineMarksFailed() throws Exception {
        GoalResponse earlyExceedGoal = goalService.create(testUser.getEmail(), new GoalRequest(
                "Strict 1-Day Cap",
                "Do not exceed 12.5 kg",
                new BigDecimal("12.50"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(1),
                new BigDecimal("28.16"),
                new BigDecimal("17.40"),
                1,
                null
        ));
        Thread.sleep(20);

        // Scenario B: reach 13.00 kg before deadline -> FAILED immediately
        logActivity(new BigDecimal("13.00"), LocalDate.now());
        GoalResponse failedBeforeDeadline = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(earlyExceedGoal.id()))
                .findFirst()
                .orElseThrow();
        assertThat(failedBeforeDeadline.status()).isEqualTo("FAILED");
        assertThat(failedBeforeDeadline.predictionStatus()).isEqualTo("FAILED");

        // Scenario C: expired goal with no activity / unachieved target at deadline -> FAILED
        GoalResponse expiredGoal = goalService.create(testUser.getEmail(), new GoalRequest(
                "Expired Unmet Cap",
                "Deadline reached with no logs",
                new BigDecimal("12.50"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(1),
                new BigDecimal("28.16"),
                new BigDecimal("17.40"),
                1,
                null
        ));
        jdbcTemplate.update(
                "UPDATE goals SET start_date = ?, started_at = ?, end_date = ? WHERE id = ?",
                LocalDate.now().minusDays(2),
                Timestamp.from(OffsetDateTime.now().minusDays(2).toInstant()),
                LocalDate.now().minusDays(1),
                expiredGoal.id()
        );

        GoalResponse failedAtDeadline = goalService.findAll(testUser.getEmail()).stream()
                .filter(g -> g.id().equals(expiredGoal.id()))
                .findFirst()
                .orElseThrow();
        assertThat(failedAtDeadline.status()).isEqualTo("FAILED");
        assertThat(failedAtDeadline.predictionStatus()).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("Test 6: Existing historical activity logs and existing goals remain intact")
    void test6_existingHistoricalActivitiesAndGoalsPreserved() throws Exception {
        logActivity(new BigDecimal("22.30"), LocalDate.now());
        long countBefore = activityLogRepository.countByUserId(testUser.getId());
        BigDecimal totalBefore = activityLogRepository.sumCo2eByUserId(testUser.getId());
        Thread.sleep(20);

        // Create new goal and verify existing legacy goal also persists cleanly
        Goal legacyGoal = new Goal();
        legacyGoal.setUser(testUser);
        legacyGoal.setTitle("Existing Historical Goal");
        legacyGoal.setBaselineEmissions(new BigDecimal("50.00"));
        legacyGoal.setTargetReductionPercentage(new BigDecimal("20.00"));
        legacyGoal.setTargetEmissions(new BigDecimal("40.00"));
        legacyGoal.setTargetValue(new BigDecimal("40.00"));
        legacyGoal.setCurrentEmissions(new BigDecimal("35.00"));
        legacyGoal.setCurrentValue(new BigDecimal("35.00"));
        legacyGoal.setCurrentReductionPercentage(new BigDecimal("30.0"));
        legacyGoal.setHasActivityData(true);
        legacyGoal.setUnit("kg CO2e");
        legacyGoal.setStartDate(LocalDate.now().minusDays(20));
        legacyGoal.setEndDate(LocalDate.now().minusDays(1));
        legacyGoal.setStatus(GoalStatus.COMPLETED);
        legacyGoal.setPredictionStatus("ACHIEVED");
        legacyGoal = goalRepository.save(legacyGoal);

        goalService.create(testUser.getEmail(), new GoalRequest(
                "New Reduction Goal",
                "Fresh goal",
                new BigDecimal("15.40"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("31.0"),
                new BigDecimal("22.30"),
                30,
                null
        ));

        // Verify all historical activity logs are untouched
        assertThat(activityLogRepository.countByUserId(testUser.getId())).isEqualTo(countBefore);
        assertThat(activityLogRepository.sumCo2eByUserId(testUser.getId())).isEqualByComparingTo(totalBefore);
        ActivityLog hist = activityLogRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(testUser.getId()).get(0);
        assertThat(hist.getCo2eKg()).isEqualByComparingTo(totalBefore);

        // Verify existing completed goal is untouched
        Goal preservedLegacy = goalRepository.findById(legacyGoal.getId()).orElseThrow();
        assertThat(preservedLegacy.getStatus()).isEqualTo(GoalStatus.COMPLETED);
        assertThat(preservedLegacy.getCurrentEmissions()).isEqualByComparingTo(new BigDecimal("35.00"));
        assertThat(preservedLegacy.getPredictionStatus()).isEqualTo("ACHIEVED");
    }
}
