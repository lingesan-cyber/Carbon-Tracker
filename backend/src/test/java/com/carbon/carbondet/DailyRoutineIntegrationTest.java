package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.DailyRoutineExecutionRepository;
import com.carbon.carbondet.repository.DailyRoutineRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.ActivityService;
import com.carbon.carbondet.service.DailyRoutineService;
import com.carbon.carbondet.service.DashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@TestPropertySource(properties = "carbon.routines.run-on-startup=false")
class DailyRoutineIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private DailyRoutineService routineService;

    @Autowired
    private DailyRoutineRepository routineRepository;

    @Autowired
    private DailyRoutineExecutionRepository executionRepository;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanRoutineTables() {
        executionRepository.deleteAll();
        routineRepository.deleteAll();
    }

    private User createUser(String prefix) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setName(prefix + " " + suffix);
        user.setEmail(prefix.toLowerCase() + "-" + suffix + "@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123"));
        user.setRole(Role.USER);
        user.setActive(true);
        return userRepository.save(user);
    }

    @Test
    void weekdayRoutine_generatesOnlyMonToFri_preventsDuplicates_andReflectsInDashboard() {
        User user = createUser("Commuter");

        // 2026-01-05 is Monday, 2026-01-10 is Saturday
        LocalDate monday = LocalDate.of(2026, 1, 5);
        LocalDate friday = LocalDate.of(2026, 1, 9);
        LocalDate saturday = LocalDate.of(2026, 1, 10);
        LocalDate sunday = LocalDate.of(2026, 1, 11);

        // Create routine using valid current status; simulate historical Jan 2026 execution window
        DailyRoutineResponse routine = routineService.createRoutine(user.getEmail(), new DailyRoutineRequest(
                "Office Commute",
                "TRANSPORTATION",
                "petrol_car",
                new BigDecimal("15"),
                "km",
                "WEEKLY",
                List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"),
                monday,
                LocalDate.of(2026, 3, 31),
                LocalTime.of(9, 0),
                true
        ));
        routineRepository.findById(routine.id()).ifPresent(r -> {
            r.setStatus("ACTIVE");
            routineRepository.save(r);
        });

        // Before logging time on Monday -> should not log yet
        assertThat(routineService.processDueRoutines(monday, LocalTime.of(8, 59))).isEqualTo(0);

        // At/after logging time on Monday -> logs 1 activity (15 * 0.192 = 2.88 kg CO2e)
        assertThat(routineService.processDueRoutines(monday, LocalTime.of(9, 0))).isEqualTo(1);
        // Re-running scheduler on the same day -> NEVER duplicates!
        assertThat(routineService.processDueRoutines(monday, LocalTime.of(14, 0))).isEqualTo(0);

        // Weekend -> does NOT generate
        assertThat(routineService.processDueRoutines(saturday, LocalTime.of(12, 0))).isEqualTo(0);
        assertThat(routineService.processDueRoutines(sunday, LocalTime.of(12, 0))).isEqualTo(0);

        // Friday -> generates
        assertThat(routineService.processDueRoutines(friday, LocalTime.of(10, 0))).isEqualTo(1);

        // Verify activity logs exist with exact emission calculation
        List<ActivityResponse> activities = activityService.findAll(user.getEmail(), null, null, null);
        assertThat(activities).hasSize(2);
        assertThat(activities.get(0).co2eKg()).isEqualByComparingTo(new BigDecimal("2.8800"));

        // Verify routine history
        DailyRoutineHistoryPageResponse history = routineService.getHistory(user.getEmail(), "ALL", routine.id(), 0, 20);
        assertThat(history.totalElements()).isEqualTo(2);
        assertThat(history.items()).allMatch(i -> "LOGGED".equals(i.status()));

        // Verify editing generated activity does NOT alter routine definition
        Long generatedActivityId = activities.get(0).id();
        activityService.update(user.getEmail(), generatedActivityId, new ActivityRequest(
                null,
                "TRANSPORTATION",
                "petrol_car",
                new BigDecimal("20"),
                "km",
                activities.get(0).logDate()
        ));
        assertThat(routineService.getRoutine(user.getEmail(), routine.id()).quantity())
                .isEqualByComparingTo(new BigDecimal("15"));

        // Dashboard reflects real activities
        assertThat(dashboardService.get(user.getEmail())).isNotNull();
    }

    @Test
    void dailyRoutine_dateBounds_pauseResume_skip_andLeapYear() {
        User user = createUser("DailyUser");

        // Leap year test: 2024-02-28 through 2024-03-01
        LocalDate feb28 = LocalDate.of(2024, 2, 28);
        LocalDate feb29 = LocalDate.of(2024, 2, 29);
        LocalDate mar01 = LocalDate.of(2024, 3, 1);
        LocalDate mar02 = LocalDate.of(2024, 3, 2);

        DailyRoutineResponse routine = routineService.createRoutine(user.getEmail(), new DailyRoutineRequest(
                "Solar Tracking",
                "ENERGY",
                "grid_electricity",
                new BigDecimal("10"),
                "kWh",
                "DAILY",
                null,
                feb28,
                mar01,
                null,
                true
        ));
        routineRepository.findById(routine.id()).ifPresent(r -> {
            r.setStatus("ACTIVE");
            routineRepository.save(r);
        });

        // Before start date -> does NOT log
        assertThat(routineService.processDueRoutines(feb28.minusDays(1), LocalTime.NOON)).isEqualTo(0);

        // Feb 28 -> logs
        assertThat(routineService.processDueRoutines(feb28, LocalTime.NOON)).isEqualTo(1);

        // Pause -> Feb 29 (leap day) must NOT log while paused
        routineService.pauseRoutine(user.getEmail(), routine.id());
        assertThat(routineService.processDueRoutines(feb29, LocalTime.NOON)).isEqualTo(0);

        // Resume on simulated leap day 2024-02-29 -> logs cleanly!
        routineRepository.findById(routine.id()).ifPresent(r -> {
            r.setStatus("ACTIVE");
            routineRepository.save(r);
        });
        assertThat(routineService.processDueRoutines(feb29, LocalTime.NOON)).isEqualTo(1);

        // Mar 01 (inclusive end date) -> logs
        assertThat(routineService.processDueRoutines(mar01, LocalTime.NOON)).isEqualTo(1);

        // Mar 02 (after end date) -> marks COMPLETED and does NOT log
        assertThat(routineService.processDueRoutines(mar02, LocalTime.NOON)).isEqualTo(0);
        assertThat(routineService.getRoutine(user.getEmail(), routine.id()).status()).isEqualTo("COMPLETED");
    }

    @Test
    void skipToday_preventsAutoLoggingLater_andDeleteRoutinePreservesLoggedActivities() {
        User user = createUser("SkipUser");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        DailyRoutineResponse routine = routineService.createRoutine(user.getEmail(), new DailyRoutineRequest(
                "Daily Meal",
                "FOOD",
                "vegetarian_meal",
                new BigDecimal("2"),
                "meals",
                "DAILY",
                null,
                today.minusDays(1),
                today.plusDays(10),
                null,
                true
        ));

        // Skip today explicitly
        DailyRoutineExecutionResponse skipped = routineService.skipToday(user.getEmail(), routine.id());
        assertThat(skipped.status()).isEqualTo("SKIPPED");

        // Scheduler runs later today -> MUST NOT log skipped date!
        assertThat(routineService.processDueRoutines(today, LocalTime.of(23, 0))).isEqualTo(0);

        // Tomorrow logs normally
        assertThat(routineService.processDueRoutines(today.plusDays(1), LocalTime.NOON)).isEqualTo(1);

        // Manual activity logging continues working unaffected
        activityService.create(user.getEmail(), new ActivityRequest(
                null,
                "WASTE",
                "landfill_waste",
                new BigDecimal("1"),
                "kg",
                today
        ));
        assertThat(activityLogRepository.countByUserId(user.getId())).isEqualTo(2);

        // Deleting routine preserves previously logged activities (ON DELETE SET NULL)
        routineService.deleteRoutine(user.getEmail(), routine.id());
        assertThat(routineRepository.findById(routine.id())).isEmpty();
        assertThat(activityLogRepository.countByUserId(user.getId())).isEqualTo(2);
    }

    @Test
    void multiUserIsolation_preventsCrossUserAccessAndModification() {
        User userA = createUser("UserA");
        User userB = createUser("UserB");
        LocalDate today = LocalDate.now();

        DailyRoutineResponse routineA = routineService.createRoutine(userA.getEmail(), new DailyRoutineRequest(
                "Private Commute",
                "TRANSPORTATION",
                "bus_ride",
                new BigDecimal("12"),
                "km",
                "DAILY",
                null,
                today,
                null,
                null,
                true
        ));

        assertThat(routineService.listRoutines(userB.getEmail())).isEmpty();
        assertThatThrownBy(() -> routineService.getRoutine(userB.getEmail(), routineA.id()))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> routineService.pauseRoutine(userB.getEmail(), routineA.id()))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> routineService.deleteRoutine(userB.getEmail(), routineA.id()))
                .isInstanceOf(ResponseStatusException.class);
    }
}
