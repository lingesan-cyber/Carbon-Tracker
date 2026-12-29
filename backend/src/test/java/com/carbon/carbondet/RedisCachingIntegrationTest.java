package com.carbon.carbondet;

import com.carbon.carbondet.dto.ActivityRequest;
import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.dto.AnalyticsResponse;
import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.DashboardResponse;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.ActivityService;
import com.carbon.carbondet.service.AnalyticsService;
import com.carbon.carbondet.service.DashboardService;
import com.github.fppt.jedismock.RedisServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RedisCachingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AnalyticsService analyticsService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityRepository;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private User user1;
    private User user2;

    private static final String USER1_EMAIL = "test.cache.user1@example.com";
    private static final String USER2_EMAIL = "test.cache.user2@example.com";

    @BeforeEach
    void setupTestData() {
        // Clear Redis cache before each test using flushDb
        redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });

        user1 = userRepository.findByEmail(USER1_EMAIL).orElseGet(() -> {
            User u = new User();
            u.setEmail(USER1_EMAIL);
            u.setName("Test Cache User 1");
            u.setPasswordHash("hashed_pw_1");
            u.setRole(Role.USER);
            return userRepository.save(u);
        });

        user2 = userRepository.findByEmail(USER2_EMAIL).orElseGet(() -> {
            User u = new User();
            u.setEmail(USER2_EMAIL);
            u.setName("Test Cache User 2");
            u.setPasswordHash("hashed_pw_2");
            u.setRole(Role.USER);
            return userRepository.save(u);
        });

        // Clean only the test users' activities to ensure complete test isolation
        // without affecting any other database records
        activityRepository.deleteAll(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(user1.getId()));
        activityRepository.deleteAll(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(user2.getId()));
    }

    @Test
    @Order(1)
    @DisplayName("1. Verify Redis connection is active and responsive")
    void testRedisConnection() {
        RedisConnectionFactory factory = redisTemplate.getConnectionFactory();
        assertThat(factory).isNotNull();
        String ping = redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<String>) RedisConnection::ping);
        assertThat(ping).isEqualTo("PONG");
    }

    @Test
    @Order(2)
    @DisplayName("2. Verify RedisTemplate JSON serialization roundtrip")
    void testRedisTemplateSerialization() {
        String key = "test:emission:roundtrip";
        CategoryEmissionResponse payload = new CategoryEmissionResponse("TRANSPORTATION", new BigDecimal("77.50"));
        redisTemplate.opsForValue().set(key, payload);

        Object retrieved = redisTemplate.opsForValue().get(key);
        assertThat(retrieved).isNotNull().isInstanceOf(CategoryEmissionResponse.class);

        CategoryEmissionResponse response = (CategoryEmissionResponse) retrieved;
        assertThat(response.category()).isEqualTo("TRANSPORTATION");
        assertThat(response.totalCo2Kg()).isEqualByComparingTo(new BigDecimal("77.50"));
    }

    @Test
    @Order(3)
    @DisplayName("3 & 4. Verify Cache MISS, Cache HIT, and Sub-100ms performance")
    void testCacheMissAndHitWithPerformanceMeasurement() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);
        String expectedKey = "analytics::" + user1.getId() + ":" + from + ":" + to;

        // 1. Initial state: verify cache entry does not exist yet (Cache MISS)
        assertThat(redisTemplate.hasKey(expectedKey)).isFalse();

        long startMiss = System.nanoTime();
        AnalyticsResponse missResponse = analyticsService.get(USER1_EMAIL, from, to);
        long durationMissMs = (System.nanoTime() - startMiss) / 1_000_000;
        System.out.printf("Cache MISS request took: %d ms%n", durationMissMs);

        assertThat(missResponse).isNotNull();
        assertThat(missResponse.from()).isEqualTo(from);
        assertThat(missResponse.to()).isEqualTo(to);

        // Key should now be stored in Redis
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(expectedKey)).isTrue()
        );

        // 2. Repeated identical request: Cache HIT (with warm-up for steady-state measurement)
        analyticsService.get(USER1_EMAIL, from, to);

        long startHit = System.nanoTime();
        AnalyticsResponse hitResponse = analyticsService.get(USER1_EMAIL, from, to);
        long durationHitMs = (System.nanoTime() - startHit) / 1_000_000;
        System.out.printf("Cache HIT request took: %d ms (Target: sub-100ms)%n", durationHitMs);

        assertThat(hitResponse).isNotNull();
        assertThat(hitResponse.from()).isEqualTo(missResponse.from());
        assertThat(hitResponse.to()).isEqualTo(missResponse.to());
        assertThat(hitResponse.daily()).isEqualTo(missResponse.daily());

        // Assert sub-100ms target for cached request
        assertThat(durationHitMs).isLessThan(100L);
    }

    @Test
    @Order(5)
    @DisplayName("5. Verify User-specific cache isolation")
    void testUserSpecificCacheIsolation() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);

        // Log an activity for User 1 only
        activityService.create(USER1_EMAIL, new ActivityRequest(
                null, "TRANSPORTATION", "petrol_car", new BigDecimal("10.00"), "km", LocalDate.of(2026, 11, 5)
        ));

        // Fetch analytics for both users
        AnalyticsResponse u1Response = analyticsService.get(USER1_EMAIL, from, to);
        AnalyticsResponse u2Response = analyticsService.get(USER2_EMAIL, from, to);

        String u1Key = "analytics::" + user1.getId() + ":" + from + ":" + to;
        String u2Key = "analytics::" + user2.getId() + ":" + from + ":" + to;

        // Keys must be completely distinct
        assertThat(u1Key).isNotEqualTo(u2Key);

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            assertThat(redisTemplate.hasKey(u1Key)).isTrue();
            assertThat(redisTemplate.hasKey(u2Key)).isTrue();
        });

        // Data must be isolated
        BigDecimal u1Total = u1Response.daily().stream()
                .filter(d -> d.date().equals(LocalDate.of(2026, 11, 5)))
                .map(d -> d.totalCo2Kg())
                .findFirst().orElse(BigDecimal.ZERO);
        BigDecimal u2Total = u2Response.daily().stream()
                .filter(d -> d.date().equals(LocalDate.of(2026, 11, 5)))
                .map(d -> d.totalCo2Kg())
                .findFirst().orElse(BigDecimal.ZERO);

        assertThat(u1Total).isGreaterThan(BigDecimal.ZERO);
        assertThat(u2Total).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @Order(6)
    @DisplayName("6. Verify Date-range-specific cache keys")
    void testDateRangeSpecificCacheKeys() {
        LocalDate range1From = LocalDate.of(2026, 11, 1);
        LocalDate range1To = LocalDate.of(2026, 11, 12);

        LocalDate range2From = LocalDate.of(2026, 10, 1);
        LocalDate range2To = LocalDate.of(2026, 10, 31);

        analyticsService.get(USER1_EMAIL, range1From, range1To);
        analyticsService.get(USER1_EMAIL, range2From, range2To);

        String key1 = "analytics::" + user1.getId() + ":" + range1From + ":" + range1To;
        String key2 = "analytics::" + user1.getId() + ":" + range2From + ":" + range2To;

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            assertThat(redisTemplate.hasKey(key1)).isTrue();
            assertThat(redisTemplate.hasKey(key2)).isTrue();
        });
        assertThat(key1).isNotEqualTo(key2);
    }

    @Test
    @Order(7)
    @DisplayName("7. Verify Dashboard caching and HIT performance")
    void testDashboardCaching() {
        String dashKey = "dashboard::" + user1.getId();
        assertThat(redisTemplate.hasKey(dashKey)).isFalse();

        long startMiss = System.nanoTime();
        DashboardResponse missDash = dashboardService.get(USER1_EMAIL);
        long missTimeMs = (System.nanoTime() - startMiss) / 1_000_000;
        System.out.printf("Dashboard MISS took: %d ms%n", missTimeMs);

        assertThat(missDash).isNotNull();
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(dashKey)).isTrue()
        );

        // Repeated identical request: Cache HIT (with warm-up for steady-state measurement)
        dashboardService.get(USER1_EMAIL);

        long startHit = System.nanoTime();
        DashboardResponse hitDash = dashboardService.get(USER1_EMAIL);
        long hitTimeMs = (System.nanoTime() - startHit) / 1_000_000;
        System.out.printf("Dashboard HIT took: %d ms (Target: sub-100ms)%n", hitTimeMs);

        assertThat(hitDash).isEqualTo(missDash);
        assertThat(hitTimeMs).isLessThan(100L);
    }

    @Test
    @Order(8)
    @DisplayName("8 & 11. Verify Activity creation invalidates cache and yields fresh data")
    void testActivityCreationInvalidationAndFreshResults() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);

        // Populate cache for User 1 and User 2
        analyticsService.get(USER1_EMAIL, from, to);
        dashboardService.get(USER1_EMAIL);
        analyticsService.get(USER2_EMAIL, from, to);
        dashboardService.get(USER2_EMAIL);

        String u1AnalyticsKey = "analytics::" + user1.getId() + ":" + from + ":" + to;
        String u1DashboardKey = "dashboard::" + user1.getId();
        String u2AnalyticsKey = "analytics::" + user2.getId() + ":" + from + ":" + to;
        String u2DashboardKey = "dashboard::" + user2.getId();

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            assertThat(redisTemplate.hasKey(u1AnalyticsKey)).isTrue();
            assertThat(redisTemplate.hasKey(u1DashboardKey)).isTrue();
            assertThat(redisTemplate.hasKey(u2AnalyticsKey)).isTrue();
            assertThat(redisTemplate.hasKey(u2DashboardKey)).isTrue();
        });

        // Create activity for User 1
        ActivityRequest req = new ActivityRequest(
                null, "TRANSPORTATION", "petrol_car", new BigDecimal("100.00"), "km", LocalDate.of(2026, 11, 5)
        );
        ActivityResponse created = activityService.create(USER1_EMAIL, req);
        assertThat(created).isNotNull();

        // User 1 caches are evicted
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            assertThat(redisTemplate.hasKey(u1AnalyticsKey)).isFalse();
            assertThat(redisTemplate.hasKey(u1DashboardKey)).isFalse();
        });

        // User 2 caches remain intact (isolation preserved)
        assertThat(redisTemplate.hasKey(u2AnalyticsKey)).isTrue();
        assertThat(redisTemplate.hasKey(u2DashboardKey)).isTrue();

        // Fresh request for User 1 yields updated emissions
        AnalyticsResponse fresh = analyticsService.get(USER1_EMAIL, from, to);
        BigDecimal nov5Total = fresh.daily().stream()
                .filter(d -> d.date().equals(LocalDate.of(2026, 11, 5)))
                .map(d -> d.totalCo2Kg())
                .findFirst().orElse(BigDecimal.ZERO);

        assertThat(nov5Total).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    @Order(9)
    @DisplayName("9. Verify Activity update invalidates cache and yields updated emissions")
    void testActivityUpdateInvalidation() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);

        ActivityRequest createReq = new ActivityRequest(
                null, "TRANSPORTATION", "petrol_car", new BigDecimal("10.00"), "km", LocalDate.of(2026, 11, 6)
        );
        ActivityResponse created = activityService.create(USER1_EMAIL, createReq);

        AnalyticsResponse cachedBefore = analyticsService.get(USER1_EMAIL, from, to);
        String u1AnalyticsKey = "analytics::" + user1.getId() + ":" + from + ":" + to;
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(u1AnalyticsKey)).isTrue()
        );

        // Update with 5x quantity
        ActivityRequest updateReq = new ActivityRequest(
                null, "TRANSPORTATION", "petrol_car", new BigDecimal("50.00"), "km", LocalDate.of(2026, 11, 6)
        );
        activityService.update(USER1_EMAIL, created.id(), updateReq);

        // Verify eviction
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(u1AnalyticsKey)).isFalse()
        );

        // Fresh request reflects updated emissions
        AnalyticsResponse cachedAfter = analyticsService.get(USER1_EMAIL, from, to);
        BigDecimal beforeEmissions = cachedBefore.daily().stream()
                .filter(d -> d.date().equals(LocalDate.of(2026, 11, 6)))
                .findFirst().orElseThrow().totalCo2Kg();
        BigDecimal afterEmissions = cachedAfter.daily().stream()
                .filter(d -> d.date().equals(LocalDate.of(2026, 11, 6)))
                .findFirst().orElseThrow().totalCo2Kg();

        assertThat(afterEmissions).isGreaterThan(beforeEmissions);
    }

    @Test
    @Order(10)
    @DisplayName("10. Verify Activity deletion invalidates cache and removes emissions")
    void testActivityDeletionInvalidation() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);

        ActivityRequest createReq = new ActivityRequest(
                null, "FOOD", "beef_meal", new BigDecimal("2.00"), "meals", LocalDate.of(2026, 11, 7)
        );
        ActivityResponse created = activityService.create(USER1_EMAIL, createReq);

        analyticsService.get(USER1_EMAIL, from, to);
        String u1AnalyticsKey = "analytics::" + user1.getId() + ":" + from + ":" + to;
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(u1AnalyticsKey)).isTrue()
        );

        // Delete the activity
        activityService.delete(USER1_EMAIL, created.id());

        // Verify eviction
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(u1AnalyticsKey)).isFalse()
        );

        // Fresh request reflects zero emissions for that day
        AnalyticsResponse cachedAfter = analyticsService.get(USER1_EMAIL, from, to);
        BigDecimal nov7Emissions = cachedAfter.daily().stream()
                .filter(d -> d.date().equals(LocalDate.of(2026, 11, 7)))
                .findFirst().orElseThrow().totalCo2Kg();

        assertThat(nov7Emissions).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @Order(12)
    @DisplayName("12. Verify Cache TTL expiration configuration")
    void testCacheTtlExpiration() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);

        analyticsService.get(USER1_EMAIL, from, to);
        dashboardService.get(USER1_EMAIL);

        String analyticsKey = "analytics::" + user1.getId() + ":" + from + ":" + to;
        String dashboardKey = "dashboard::" + user1.getId();

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            assertThat(redisTemplate.hasKey(analyticsKey)).isTrue();
            assertThat(redisTemplate.hasKey(dashboardKey)).isTrue();
        });

        Long analyticsTtl = redisTemplate.getExpire(analyticsKey, TimeUnit.SECONDS);
        Long dashboardTtl = redisTemplate.getExpire(dashboardKey, TimeUnit.SECONDS);

        System.out.printf("Analytics key TTL: %d seconds (Configured: 30m / 1800s)%n", analyticsTtl);
        System.out.printf("Dashboard key TTL: %d seconds (Configured: 15m / 900s)%n", dashboardTtl);

        // Verify positive TTL is set within expected range
        assertThat(analyticsTtl).isNotNull();
        assertThat(analyticsTtl).isGreaterThan(0L).isLessThanOrEqualTo(1800L);

        assertThat(dashboardTtl).isNotNull();
        assertThat(dashboardTtl).isGreaterThan(0L).isLessThanOrEqualTo(900L);

        // Verify explicit short-lived key expiration
        String shortLivedKey = "test:ttl:ephemeral";
        redisTemplate.opsForValue().set(shortLivedKey, "temporary", 1, TimeUnit.SECONDS);
        assertThat(redisTemplate.hasKey(shortLivedKey)).isTrue();

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertThat(redisTemplate.hasKey(shortLivedKey)).isFalse()
        );
    }
}
