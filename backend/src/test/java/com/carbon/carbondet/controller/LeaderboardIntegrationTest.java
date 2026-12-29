package com.carbon.carbondet.controller;

import com.carbon.carbondet.AbstractIntegrationTest;
import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.AuthService;
import com.carbon.carbondet.service.CacheInvalidationService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class LeaderboardIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private LeaderboardController leaderboardController;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private CacheInvalidationService cacheInvalidationService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private User user1;
    private User user2;
    private User deactivatedUser;
    private Authentication user1Auth;
    private MockMvc mockMvc;

    private static final List<String> GENERATED_NAME_PREFIXES = List.of(
            "Eco Explorer #", "Green Champion #", "Sustainability Pioneer #", "Carbon Reducer #",
            "Earth Guardian #", "Climate Hero #", "Planet Protector #", "Eco Warrior #",
            "Clean Energy Advocate #", "Zero Waste Pioneer #", "Nature Defender #", "Forest Friend #"
    );

    @BeforeEach
    void setupData() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        cacheInvalidationService.evictLeaderboardCache();
        // Deactivate any leftover users from non-transactional tests in this transaction (rolled back after test)
        userRepository.findAll().forEach(existing -> {
            if (existing.isActive()) {
                existing.setActive(false);
                userRepository.save(existing);
            }
        });
        user1 = new User();
        user1.setName("Alice Eco");
        user1.setEmail("alice@leaderboard.local");
        user1.setPasswordHash(passwordEncoder.encode("password123"));
        user1.setRole(Role.USER);
        user1.setActive(true);
        user1 = userRepository.save(user1);

        user2 = new User();
        user2.setName("Bob Green");
        user2.setEmail("bob@leaderboard.local");
        user2.setPasswordHash(passwordEncoder.encode("password123"));
        user2.setRole(Role.USER);
        user2.setActive(true);
        user2 = userRepository.save(user2);

        deactivatedUser = new User();
        deactivatedUser.setName("Deactivated User");
        deactivatedUser.setEmail("deactivated@leaderboard.local");
        deactivatedUser.setPasswordHash(passwordEncoder.encode("password123"));
        deactivatedUser.setRole(Role.USER);
        deactivatedUser.setActive(false);
        deactivatedUser = userRepository.save(deactivatedUser);

        LocalDate today = LocalDate.now();

        // User 1 logs: 15.00 kg in Transportation, 10.00 kg in Energy = 25.00 kg total
        ActivityLog a1 = new ActivityLog();
        a1.setUser(user1);
        a1.setCategory("TRANSPORTATION");
        a1.setActivityType("bus_ride");
        a1.setQuantity(new BigDecimal("100"));
        a1.setUnit("km");
        a1.setLogDate(today);
        a1.setEmissionFactorSnapshot(new BigDecimal("0.1500"));
        a1.setCo2eKg(new BigDecimal("15.00"));
        activityLogRepository.save(a1);

        ActivityLog a2 = new ActivityLog();
        a2.setUser(user1);
        a2.setCategory("ENERGY");
        a2.setActivityType("grid_electricity");
        a2.setQuantity(new BigDecimal("50"));
        a2.setUnit("kWh");
        a2.setLogDate(today);
        a2.setEmissionFactorSnapshot(new BigDecimal("0.2000"));
        a2.setCo2eKg(new BigDecimal("10.00"));
        activityLogRepository.save(a2);

        // User 2 logs: 12.00 kg in Food = 12.00 kg total (User 2 has lower emissions -> Rank 1!)
        ActivityLog a3 = new ActivityLog();
        a3.setUser(user2);
        a3.setCategory("FOOD");
        a3.setActivityType("vegetarian_meal");
        a3.setQuantity(new BigDecimal("10"));
        a3.setUnit("meals");
        a3.setLogDate(today);
        a3.setEmissionFactorSnapshot(new BigDecimal("1.2000"));
        a3.setCo2eKg(new BigDecimal("12.00"));
        activityLogRepository.save(a3);

        // Deactivated user logs: 5.00 kg (must NOT appear in eligible participants!)
        ActivityLog a4 = new ActivityLog();
        a4.setUser(deactivatedUser);
        a4.setCategory("WASTE");
        a4.setActivityType("food_compost");
        a4.setQuantity(new BigDecimal("10"));
        a4.setUnit("kg");
        a4.setLogDate(today);
        a4.setEmissionFactorSnapshot(new BigDecimal("0.5000"));
        a4.setCo2eKg(new BigDecimal("5.00"));
        activityLogRepository.save(a4);

        user1Auth = new UsernamePasswordAuthenticationToken(user1.getEmail(), null, List.of());
    }

    @Test
    @DisplayName("Leaderboard overview returns complete dashboard with ranking, benchmarks, categories")
    void testGetOverviewEndpoint() {
        ResponseEntity<LeaderboardOverviewResponse> responseEntity =
                leaderboardController.getOverview("THIS_MONTH", user1Auth);

        assertThat(responseEntity.getStatusCode().is2xxSuccessful()).isTrue();
        LeaderboardOverviewResponse response = responseEntity.getBody();
        assertThat(response).isNotNull();

        assertThat(response.period()).isEqualTo("THIS_MONTH");
        assertThat(response.myPerformance().carbonFootprint()).isEqualByComparingTo("25.00");
        assertThat(response.myPerformance().rank()).isEqualTo(2); // User 1 is 2nd because 25kg > 12kg
        assertThat(response.benchmark().communityAverage()).isEqualByComparingTo("18.50"); // (25 + 12) / 2 = 18.5
        assertThat(response.topLeaders()).isNotEmpty();
        assertThat(response.topLeaders().get(0).rank()).isEqualTo(1); // User 2 is 1st (12kg)
        assertThat(response.categoryBenchmarks()).hasSize(5);
    }

    @Test
    @DisplayName("Leaderboard displays exact registered users.name, maps DB user IDs, sets YOU flag, and never generates fake aliases or exposes sensitive data")
    void testRealUserIdentitiesAndNoGeneratedNames() {
        ResponseEntity<LeaderboardOverviewResponse> responseEntity =
                leaderboardController.getOverview("THIS_MONTH", user1Auth);

        LeaderboardOverviewResponse response = responseEntity.getBody();
        assertThat(response).isNotNull();
        assertThat(response.topLeaders()).hasSize(2);

        // Rank 1: Bob Green (user2, 12.00 kg)
        LeaderboardUserRankResponse rank1 = response.topLeaders().get(0);
        assertThat(rank1.userId()).isEqualTo(user2.getId());
        assertThat(rank1.displayName()).isEqualTo(user2.getName());
        assertThat(rank1.displayName()).isEqualTo("Bob Green");
        assertThat(rank1.isCurrentUser()).isFalse();
        assertThat(rank1.carbonFootprint()).isEqualByComparingTo("12.00");

        // Rank 2: Alice Eco (user1, 25.00 kg) - exact users.name + isCurrentUser=true for YOU badge
        LeaderboardUserRankResponse rank2 = response.topLeaders().get(1);
        assertThat(rank2.userId()).isEqualTo(user1.getId());
        assertThat(rank2.displayName()).isEqualTo(user1.getName());
        assertThat(rank2.displayName()).isEqualTo("Alice Eco");
        assertThat(rank2.isCurrentUser()).isTrue();
        assertThat(rank2.carbonFootprint()).isEqualByComparingTo("25.00");

        // Every participant maps to an existing active Role.USER in DB and has no generated alias or sensitive fields
        assertRealEligibleDatabaseIdentities(response.topLeaders(), user1.getId());
    }

    @Test
    @DisplayName("Zero-activity eligible users display 0.00 kg with their real database identity")
    void testZeroActivityUserDisplaysRealIdentity() {
        User zeroUser = new User();
        zeroUser.setName("Meera Patel");
        zeroUser.setEmail("meera_" + System.nanoTime() + "@leaderboard.local");
        zeroUser.setPasswordHash(passwordEncoder.encode("password123"));
        zeroUser.setRole(Role.USER);
        zeroUser.setActive(true);
        zeroUser = userRepository.save(zeroUser);

        cacheInvalidationService.evictLeaderboardCache();

        LeaderboardOverviewResponse response = leaderboardController.getOverview("THIS_MONTH", user1Auth).getBody();
        assertThat(response).isNotNull();
        assertThat(response.totalEligibleUsers()).isEqualTo(3);

        LeaderboardUserRankResponse zeroLeader = response.topLeaders().get(0);
        assertThat(zeroLeader.rank()).isEqualTo(1);
        assertThat(zeroLeader.userId()).isEqualTo(zeroUser.getId());
        assertThat(zeroLeader.displayName()).isEqualTo("Meera Patel");
        assertThat(zeroLeader.carbonFootprint()).isEqualByComparingTo("0.00");
        assertThat(zeroLeader.isCurrentUser()).isFalse();

        assertRealEligibleDatabaseIdentities(response.topLeaders(), user1.getId());
    }

    @Test
    @DisplayName("HTTP /api/leaderboard/overview returns real user names, YOU flag, and hides emails and password hashes")
    void testHttpLeaderboardJsonResponse() throws Exception {
        String token = jwtService.generateToken(user1.getEmail(), user1.getId());

        MvcResult result = mockMvc.perform(get("/api/leaderboard/overview")
                        .param("period", "THIS_MONTH")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        assertThat(json).contains("Alice Eco", "Bob Green");
        assertThat(json).contains("\"userId\":" + user1.getId(), "\"userId\":" + user2.getId());
        assertThat(json).contains("\"displayName\":\"Bob Green\",\"isCurrentUser\":false");
        assertThat(json).contains("\"displayName\":\"Alice Eco\",\"isCurrentUser\":true");
        assertThat(json).doesNotContain(user1.getEmail(), user2.getEmail(), deactivatedUser.getEmail());
        assertThat(json).doesNotContain(user1.getPasswordHash(), user2.getPasswordHash(), "passwordHash");
        for (String prefix : GENERATED_NAME_PREFIXES) {
            assertThat(json).doesNotContain(prefix);
        }
    }

    @Test
    @DisplayName("Redis versioned cache ignores legacy stale anonymous entries and evicts only leaderboard keys")
    void testRedisStaleCacheDoesNotServeAnonymousNamesAndPreservesOtherCaches() {
        String legacyStaleKey = "leaderboard::THIS_MONTH:" + user1.getId();
        String unrelatedDashboardKey = "dashboard::" + user1.getId();

        LeaderboardOverviewResponse staleAnonymousPayload = new LeaderboardOverviewResponse(
                "THIS_MONTH",
                "This Month",
                LocalDate.now().withDayOfMonth(1),
                LocalDate.now(),
                2,
                false,
                5,
                "2026-12-08T20:17:08+05:30",
                new LeaderboardMyPerformanceResponse(2, 2, 0, new BigDecimal("25.00"), 0.0, 0, 0, "Eco Beginner", "award", "STABLE"),
                new LeaderboardBenchmarkResponse(new BigDecimal("25.00"), new BigDecimal("18.50"), new BigDecimal("12.00"), null, false, 35.1, 0.0, 0.0, ""),
                List.of(
                        new LeaderboardUserRankResponse(null, 1, "Eco Explorer #748", false, new BigDecimal("12.00"), 0, "Eco Tracker", "award", 0),
                        new LeaderboardUserRankResponse(null, 2, "Alice Eco (You)", true, new BigDecimal("25.00"), 0, "Eco Tracker", "award", 0)
                ),
                List.of(),
                null
        );

        redisTemplate.opsForValue().set(legacyStaleKey, staleAnonymousPayload);
        redisTemplate.opsForValue().set(unrelatedDashboardKey, Map.of("status", "keep"));

        LeaderboardOverviewResponse freshResponse = leaderboardController.getOverview("THIS_MONTH", user1Auth).getBody();
        assertThat(freshResponse).isNotNull();
        assertRealEligibleDatabaseIdentities(freshResponse.topLeaders(), user1.getId());
        assertThat(freshResponse.topLeaders())
                .extracting(LeaderboardUserRankResponse::displayName)
                .containsExactly("Bob Green", "Alice Eco");

        String versionedKey = "leaderboard::v2:THIS_MONTH:" + user1.getId();
        assertThat(redisTemplate.hasKey(versionedKey)).isTrue();

        // Evicting leaderboard cache clears leaderboard keys while keeping unrelated dashboard cache intact
        cacheInvalidationService.evictLeaderboardCache();
        assertThat(redisTemplate.hasKey(versionedKey)).isFalse();
        assertThat(redisTemplate.hasKey(unrelatedDashboardKey)).isTrue();
    }

    @Test
    @DisplayName("Leaderboard excludes deactivated accounts from eligible ranking and averages")
    void testExcludesDeactivatedAccounts() {
        ResponseEntity<LeaderboardOverviewResponse> responseEntity =
                leaderboardController.getOverview("THIS_MONTH", user1Auth);

        LeaderboardOverviewResponse response = responseEntity.getBody();
        assertThat(response).isNotNull();

        // Only Alice and Bob are active (deactivated user with 5kg is excluded)
        assertThat(response.totalEligibleUsers()).isEqualTo(2);
        assertThat(response.topLeaders().get(0).carbonFootprint()).isEqualByComparingTo("12.00"); // User 2, NOT deactivated user
    }

    @Test
    @DisplayName("Separate endpoints for rankings, benchmarks, and my-performance work seamlessly")
    void testSubEndpoints() {
        ResponseEntity<List<LeaderboardUserRankResponse>> rankings =
                leaderboardController.getRankings("THIS_MONTH", 0, 10, user1Auth);
        assertThat(rankings.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(rankings.getBody()).isNotEmpty();

        ResponseEntity<LeaderboardBenchmarkResponse> benchmarks =
                leaderboardController.getBenchmarks("THIS_MONTH", user1Auth);
        assertThat(benchmarks.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(benchmarks.getBody().communityAverage()).isEqualByComparingTo("18.50");

        ResponseEntity<List<CategoryBenchmarkResponse>> categories =
                leaderboardController.getCategoryBenchmarks("THIS_MONTH", user1Auth);
        assertThat(categories.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(categories.getBody()).hasSize(5);

        ResponseEntity<LeaderboardMyPerformanceResponse> performance =
                leaderboardController.getMyPerformance("THIS_MONTH", user1Auth);
        assertThat(performance.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(performance.getBody().rank()).isEqualTo(2);
    }

    @Test
    @DisplayName("Includes active USER accounts without activities or outside period, while excluding ADMIN, inactive, and ORGANIZATION across all periods")
    void testEligibilityAcrossUsersAndAllTimeFilters() {
        // 1. Active USER with ZERO activity logs
        User noActivityUser = new User();
        noActivityUser.setName("Zero Activity User");
        noActivityUser.setEmail("noact_" + System.nanoTime() + "@leaderboard.local");
        noActivityUser.setPasswordHash(passwordEncoder.encode("password123"));
        noActivityUser.setRole(Role.USER);
        noActivityUser.setActive(true);
        userRepository.save(noActivityUser);

        // 2. Active USER whose activity occurred LAST_MONTH (outside THIS_MONTH)
        User lastMonthUser = new User();
        lastMonthUser.setName("Last Month User");
        lastMonthUser.setEmail("lastmonth_" + System.nanoTime() + "@leaderboard.local");
        lastMonthUser.setPasswordHash(passwordEncoder.encode("password123"));
        lastMonthUser.setRole(Role.USER);
        lastMonthUser.setActive(true);
        lastMonthUser = userRepository.save(lastMonthUser);

        ActivityLog oldAct = new ActivityLog();
        oldAct.setUser(lastMonthUser);
        oldAct.setCategory("ENERGY");
        oldAct.setActivityType("grid_electricity");
        oldAct.setQuantity(new BigDecimal("40"));
        oldAct.setUnit("kWh");
        oldAct.setLogDate(LocalDate.now().minusMonths(1).withDayOfMonth(10));
        oldAct.setEmissionFactorSnapshot(new BigDecimal("0.2000"));
        oldAct.setCo2eKg(new BigDecimal("8.00"));
        activityLogRepository.save(oldAct);

        // 3. Active ADMIN user WITH an activity log (must still be EXCLUDED!)
        User adminUser = new User();
        adminUser.setName("Leaderboard Excluded Admin");
        adminUser.setEmail("admin_" + System.nanoTime() + "@leaderboard.local");
        adminUser.setPasswordHash(passwordEncoder.encode("password123"));
        adminUser.setRole(Role.ADMIN);
        adminUser.setActive(true);
        adminUser = userRepository.save(adminUser);

        ActivityLog adminAct = new ActivityLog();
        adminAct.setUser(adminUser);
        adminAct.setCategory("FOOD");
        adminAct.setActivityType("vegetarian_meal");
        adminAct.setQuantity(new BigDecimal("5"));
        adminAct.setUnit("meals");
        adminAct.setLogDate(LocalDate.now());
        adminAct.setEmissionFactorSnapshot(new BigDecimal("0.6000"));
        adminAct.setCo2eKg(new BigDecimal("3.00"));
        activityLogRepository.save(adminAct);

        // 4. Organization account in organizations table (must NOT affect user leaderboard count)
        Organization org = new Organization();
        org.setOrganizationName("Leaderboard Excluded Org");
        org.setEmail("org_" + System.nanoTime() + "@leaderboard.local");
        org.setPasswordHash(passwordEncoder.encode("password123"));
        org.setStatus(OrganizationStatus.ACTIVE);
        organizationRepository.save(org);

        cacheInvalidationService.evictLeaderboardCache();

        // Eligible active Role.USER count = 4 (user1, user2, noActivityUser, lastMonthUser)
        // Excluded: deactivatedUser (inactive), adminUser (Role.ADMIN), org (Organization)
        for (String period : List.of("THIS_MONTH", "LAST_MONTH", "LAST_3_MONTHS", "ALL_TIME")) {
            LeaderboardOverviewResponse resp = leaderboardController.getOverview(period, user1Auth).getBody();
            assertThat(resp).isNotNull();
            assertThat(resp.totalEligibleUsers())
                    .as("Participant count for period " + period)
                    .isEqualTo(4);
            assertThat(resp.myPerformance().totalParticipants()).isEqualTo(4);
            assertThat(resp.topLeaders()).hasSize(4);
            assertRealEligibleDatabaseIdentities(resp.topLeaders(), user1.getId());
            assertThat(resp.topLeaders())
                    .extracting(LeaderboardUserRankResponse::displayName)
                    .doesNotContain("Deactivated User", "Leaderboard Excluded Admin", "Leaderboard Excluded Org");
        }

        // Verify THIS_MONTH sums ONLY current-month emissions (25 + 12 + 0 + 0) / 4 = 9.25 (admin 3.00 & inactive 5.00 excluded)
        LeaderboardOverviewResponse thisMonth = leaderboardController.getOverview("THIS_MONTH", user1Auth).getBody();
        assertThat(thisMonth.benchmark().communityAverage()).isEqualByComparingTo("9.25");

        // Verify LAST_MONTH reflects lastMonthUser's 8.00 kg (0 + 0 + 0 + 8) / 4 = 2.00
        LeaderboardOverviewResponse lastMonth = leaderboardController.getOverview("LAST_MONTH", user1Auth).getBody();
        assertThat(lastMonth.benchmark().communityAverage()).isEqualByComparingTo("2.00");

        // Verify ALL_TIME sums (25 + 12 + 0 + 8) / 4 = 11.25 (excludes admin 3.00 and inactive 5.00)
        LeaderboardOverviewResponse allTime = leaderboardController.getOverview("ALL_TIME", user1Auth).getBody();
        assertThat(allTime.benchmark().communityAverage()).isEqualByComparingTo("11.25");

        // Verify newly registered USER immediately updates participant count and displays exact registered name
        RegisterRequest reg = new RegisterRequest();
        reg.setName("Newly Joined Member");
        reg.setEmail("newmember_" + System.nanoTime() + "@leaderboard.local");
        reg.setPassword("Password123!");
        User registered = authService.register(reg);

        LeaderboardOverviewResponse afterRegister = leaderboardController.getOverview("THIS_MONTH", user1Auth).getBody();
        assertThat(afterRegister.totalEligibleUsers()).isEqualTo(5);
        assertRealEligibleDatabaseIdentities(afterRegister.topLeaders(), user1.getId());
        assertThat(afterRegister.topLeaders())
                .anySatisfy(leader -> {
                    assertThat(leader.userId()).isEqualTo(registered.getId());
                    assertThat(leader.displayName()).isEqualTo("Newly Joined Member");
                    assertThat(leader.carbonFootprint()).isEqualByComparingTo("0.00");
                });
    }

    private void assertRealEligibleDatabaseIdentities(List<LeaderboardUserRankResponse> leaders, Long expectedCurrentUserId) {
        Map<Long, User> dbUsersById = userRepository.findAllById(
                leaders.stream().map(LeaderboardUserRankResponse::userId).collect(Collectors.toSet())
        ).stream().collect(Collectors.toMap(User::getId, u -> u));

        Set<Long> seenUserIds = leaders.stream().map(LeaderboardUserRankResponse::userId).collect(Collectors.toSet());
        assertThat(seenUserIds).hasSize(leaders.size());

        long currentUserCount = leaders.stream().filter(LeaderboardUserRankResponse::isCurrentUser).count();
        assertThat(currentUserCount).isLessThanOrEqualTo(1L);

        for (LeaderboardUserRankResponse leader : leaders) {
            assertThat(leader.userId()).isNotNull();
            User dbUser = dbUsersById.get(leader.userId());
            assertThat(dbUser).as("Leader userId %s must exist in DB", leader.userId()).isNotNull();
            assertThat(dbUser.isActive()).isTrue();
            assertThat(dbUser.getRole()).isEqualTo(Role.USER);
            assertThat(leader.displayName()).isEqualTo(dbUser.getName());
            assertThat(leader.isCurrentUser()).isEqualTo(leader.userId().equals(expectedCurrentUserId));
            assertThat(leader.displayName()).doesNotContain("@", "(You)");
            for (String prefix : GENERATED_NAME_PREFIXES) {
                assertThat(leader.displayName()).doesNotStartWith(prefix);
            }
        }
    }
}
