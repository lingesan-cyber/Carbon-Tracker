package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.RecommendationOverviewResponse;
import com.carbon.carbondet.dto.RecommendationSummaryResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    private static final String USER_EMAIL = "testuser@example.com";

    @Mock
    private ActivityLogRepository activityRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private HttpClient mockHttpClient;

    private ObjectMapper objectMapper;
    private RecommendationService recommendationService;

    private User testUser;
    private List<ActivityLog> mockLogs;

    private final String sampleGeminiJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "{\\"summary\\": \\"Great progress on reducing car travel.\\", \\"totalPotentialReductionKg\\": 15.0, \\"totalPotentialReductionPercentage\\": 20.0, \\"recommendations\\": [{\\"category\\": \\"TRANSPORTATION\\", \\"activityName\\": \\"Transit Substitution\\", \\"currentEmissionsKg\\": 50.0, \\"emissionPattern\\": \\"Frequent driving\\", \\"action\\": \\"Use Metro 2 days a week\\", \\"rationale\\": \\"Cuts emissions significantly\\", \\"estimatedPotentialReductionKg\\": 15.0, \\"difficulty\\": \\"Easy\\", \\"impact\\": \\"High\\"}]}"
                      }
                    ]
                  }
                }
              ]
            }
            """;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        recommendationService = new RecommendationService(activityRepository, userRepository, objectMapper, mockHttpClient);

        testUser = new User();
        testUser.setId(101L);
        testUser.setEmail(USER_EMAIL);
        testUser.setName("Test User");

        ActivityLog act1 = new ActivityLog();
        act1.setId(1L);
        act1.setUser(testUser);
        act1.setCategory("TRANSPORTATION");
        act1.setActivityType("petrol_car");
        act1.setCo2eKg(new BigDecimal("50.00"));
        act1.setLogDate(LocalDate.now().minusDays(5));

        ActivityLog act2 = new ActivityLog();
        act2.setId(2L);
        act2.setUser(testUser);
        act2.setCategory("FOOD");
        act2.setActivityType("beef_meal");
        act2.setCo2eKg(new BigDecimal("30.00"));
        act2.setLogDate(LocalDate.now().minusDays(3));

        mockLogs = List.of(act1, act2);
    }

    @Test
    void getRecommendations_whenNoActivities_returnsEmptySummaryWithoutFabricatedData() {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of());

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, false);

        assertThat(response).isNotNull();
        assertThat(response.totalActivitiesLogged()).isEqualTo(0);
        assertThat(response.totalEmissionsKg()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.topCategories()).isEmpty();
        assertThat(response.recommendations()).isEmpty();
        assertThat(response.statusMessage()).isEqualTo("NO_ACTIVITIES");
        assertThat(response.aiAvailable()).isTrue();
    }

    @Test
    void getRecommendations_whenActivitiesExist_aggregatesCategoriesCorrectly() {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        // When Gemini key is not configured
        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "");

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, false);

        assertThat(response).isNotNull();
        assertThat(response.totalActivitiesLogged()).isEqualTo(2);
        assertThat(response.totalEmissionsKg()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(response.topCategories()).hasSize(2);

        // Transportation should be top rank (50 kg)
        assertThat(response.topCategories().get(0).category()).isEqualTo("TRANSPORTATION");
        assertThat(response.topCategories().get(0).totalEmissionsKg()).isEqualByComparingTo(new BigDecimal("50.00"));

        // Food should be rank 2 (30 kg)
        assertThat(response.topCategories().get(1).category()).isEqualTo("FOOD");
        assertThat(response.topCategories().get(1).totalEmissionsKg()).isEqualByComparingTo(new BigDecimal("30.00"));

        // Gemini key missing should result in aiAvailable false and clear message
        assertThat(response.aiAvailable()).isFalse();
        assertThat(response.statusMessage()).isEqualTo("API_KEY_MISSING");
    }

    @Test
    void getRecommendations_cacheHitAndEviction() {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of());

        // First call populates cache
        RecommendationSummaryResponse first = recommendationService.getRecommendations(USER_EMAIL, false);
        // Second call should return cached response without querying repo again
        RecommendationSummaryResponse second = recommendationService.getRecommendations(USER_EMAIL, false);

        assertThat(first).isSameAs(second);
        verify(activityRepository, times(1))
                .findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(eq(101L), any(LocalDate.class), any(LocalDate.class));

        // Evict user cache
        recommendationService.evictUserCache(101L);

        // Third call should query repo again
        recommendationService.getRecommendations(USER_EMAIL, false);
        verify(activityRepository, times(2))
                .findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(eq(101L), any(LocalDate.class), any(LocalDate.class));
    }

    @Test
    void getRecommendations_cachesPerLanguageSeparately() {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of());

        RecommendationSummaryResponse enResponse = recommendationService.getRecommendations(USER_EMAIL, false, "en");
        RecommendationSummaryResponse taResponse = recommendationService.getRecommendations(USER_EMAIL, false, "ta");

        assertThat(enResponse).isNotSameAs(taResponse);
        assertThat(enResponse.aiSummary()).contains("No activities logged");
        assertThat(taResponse.aiSummary()).contains("கடந்த 30 நாட்களில்");

        // Repeat call with ta returns cached ta
        RecommendationSummaryResponse taCached = recommendationService.getRecommendations(USER_EMAIL, false, "ta");
        assertThat(taCached).isSameAs(taResponse);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_normalGeminiResponse_success() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");

        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.statusCode()).thenReturn(200);
        when(mockResponse.body()).thenReturn(sampleGeminiJson);
        when(mockResponse.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));

        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(mockResponse);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response).isNotNull();
        assertThat(response.aiAvailable()).isTrue();
        assertThat(response.statusMessage()).isEqualTo("SUCCESS");
        assertThat(response.recommendations()).hasSize(1);
        assertThat(response.recommendations().get(0).activityName()).isEqualTo("Transit Substitution");
        assertThat(response.recommendations().get(0).difficulty()).isEqualTo("Easy");
        assertThat(response.recommendations().get(0).impact()).isEqualTo("High");
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_simulated503_retriesAndRecovers() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");
        ReflectionTestUtils.setField(recommendationService, "maxRetries", 1);

        HttpResponse<String> resp503 = mock(HttpResponse.class);
        when(resp503.statusCode()).thenReturn(503);
        when(resp503.body()).thenReturn("{\"error\":{\"code\":503,\"message\":\"Model currently experiencing high demand\"}}");
        when(resp503.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(sampleGeminiJson);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));

        // First attempt returns 503, retry returns 200
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(resp503)
                .thenReturn(resp200);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response).isNotNull();
        assertThat(response.aiAvailable()).isTrue();
        assertThat(response.statusMessage()).isEqualTo("SUCCESS");
        assertThat(response.recommendations()).hasSize(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_simulatedTimeout_fallsBackToNextModelAndSucceeds() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");
        ReflectionTestUtils.setField(recommendationService, "configuredModel", "model-primary");
        ReflectionTestUtils.setField(recommendationService, "configuredFallbacks", "model-backup");
        ReflectionTestUtils.setField(recommendationService, "maxRetries", 0); // 1 attempt per model for fast test

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(sampleGeminiJson);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));

        // Primary model times out, fallback model succeeds
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("Request timed out"))
                .thenReturn(resp200);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response).isNotNull();
        assertThat(response.aiAvailable()).isTrue();
        assertThat(response.statusMessage()).isEqualTo("SUCCESS");
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_allModelsUnavailable_returnsGracefulFallbackWithoutThrowing() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");
        ReflectionTestUtils.setField(recommendationService, "configuredModel", "model-1");
        ReflectionTestUtils.setField(recommendationService, "configuredFallbacks", "model-2");
        ReflectionTestUtils.setField(recommendationService, "maxRetries", 0);

        HttpResponse<String> resp503 = mock(HttpResponse.class);
        when(resp503.statusCode()).thenReturn(503);
        when(resp503.body()).thenReturn("{\"error\":{\"code\":503,\"message\":\"Service Unavailable\"}}");
        when(resp503.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));

        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(resp503);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true, "ta");

        // Application does NOT crash, returns graceful response with localized message and real emission numbers
        assertThat(response).isNotNull();
        assertThat(response.aiAvailable()).isFalse();
        assertThat(response.statusMessage()).isEqualTo("AI_SERVICE_UNAVAILABLE");
        assertThat(response.aiSummary()).contains("AI சேவை தற்காலிகமாக பிஸியாக உள்ளது");
        assertThat(response.totalEmissionsKg()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(response.topCategories()).hasSize(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_concurrentRequestsForSameUser_sharesSingleInFlightExecution() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(sampleGeminiJson);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));

        // Artificial delay to simulate in-flight execution
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenAnswer(invocation -> {
                    Thread.sleep(150);
                    return resp200;
                });

        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Future<RecommendationSummaryResponse> f1 = executor.submit(() -> recommendationService.getRecommendations(USER_EMAIL, true));
        java.util.concurrent.Future<RecommendationSummaryResponse> f2 = executor.submit(() -> recommendationService.getRecommendations(USER_EMAIL, true));

        RecommendationSummaryResponse r1 = f1.get();
        RecommendationSummaryResponse r2 = f2.get();
        executor.shutdown();

        assertThat(r1).isNotNull();
        assertThat(r2).isNotNull();
        assertThat(r1.statusMessage()).isEqualTo("SUCCESS");
        assertThat(r2.statusMessage()).isEqualTo("SUCCESS");

        // The HTTP client should only be called once because the second concurrent thread joined the in-flight future
        verify(mockHttpClient, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void maskApiKey_stripsApiKeyParameters() {
        String input = "https://generativelanguage.googleapis.com/v1beta/models/gemini:generateContent?key=AIzaSySecretKey123&other=val";
        String masked = recommendationService.maskApiKey(input);
        assertThat(masked).doesNotContain("AIzaSySecretKey123");
        assertThat(masked).contains("key=***");
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_positiveReduction_preservesPositiveAmountAndValidProjectedEmissions() throws Exception {
        ActivityLog log1 = new ActivityLog();
        log1.setId(10L);
        log1.setUser(testUser);
        log1.setCategory("TRANSPORTATION");
        log1.setActivityType("petrol_car");
        log1.setCo2eKg(new BigDecimal("399.70"));
        log1.setLogDate(LocalDate.now().minusDays(2));

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(log1));

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");

        String json = """
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "text": "{\\"summary\\": \\"Cut commute emissions.\\", \\"totalPotentialReductionKg\\": 98.5, \\"totalPotentialReductionPercentage\\": 24.6, \\"recommendations\\": [{\\"category\\": \\"TRANSPORTATION\\", \\"activityName\\": \\"Public Transit\\", \\"currentEmissionsKg\\": 399.7, \\"emissionPattern\\": \\"Daily car use\\", \\"action\\": \\"Take transit\\", \\"rationale\\": \\"Saves fuel\\", \\"estimatedPotentialReductionKg\\": 98.5, \\"difficulty\\": \\"Medium\\", \\"impact\\": \\"High\\"}]}"
                      }]
                    }
                  }]
                }
                """;

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(json);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(resp200);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response.totalEmissionsKg()).isEqualByComparingTo(new BigDecimal("399.70"));
        assertThat(response.totalPotentialReductionKg()).isEqualByComparingTo(new BigDecimal("98.50"));
        assertThat(response.totalPotentialReductionPercentage()).isEqualByComparingTo(new BigDecimal("24.6"));
        BigDecimal projected = response.totalEmissionsKg().subtract(response.totalPotentialReductionKg());
        assertThat(projected).isEqualByComparingTo(new BigDecimal("301.20"));

        RecommendationOverviewResponse overview = recommendationService.getOverviewOnly(USER_EMAIL, "en");
        assertThat(overview.potentialMonthlyReductionKg()).isEqualByComparingTo(new BigDecimal("98.50"));
        assertThat(overview.potentialMonthlyReductionPercentage()).isEqualByComparingTo(new BigDecimal("24.6"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_zeroReduction_returnsZeroKgAndZeroPercent() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");

        String json = """
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "text": "{\\"summary\\": \\"No immediate cuts identified.\\", \\"totalPotentialReductionKg\\": 0.0, \\"totalPotentialReductionPercentage\\": 12.0, \\"recommendations\\": []}"
                      }]
                    }
                  }]
                }
                """;

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(json);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(resp200);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response.totalPotentialReductionKg()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(response.totalPotentialReductionPercentage()).isEqualByComparingTo(new BigDecimal("0.0"));
        assertThat(response.recommendations()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_negativeAiReduction_clampsToZeroWithoutInvertingSign() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");

        String json = """
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "text": "{\\"summary\\": \\"Invalid negative response test.\\", \\"totalPotentialReductionKg\\": -25.0, \\"totalPotentialReductionPercentage\\": -15.0, \\"recommendations\\": [{\\"category\\": \\"TRANSPORTATION\\", \\"activityName\\": \\"Car\\", \\"currentEmissionsKg\\": 50.0, \\"emissionPattern\\": \\"Drive\\", \\"action\\": \\"Walk\\", \\"rationale\\": \\"Lowers CO2\\", \\"estimatedPotentialReductionKg\\": -10.0, \\"difficulty\\": \\"Easy\\", \\"impact\\": \\"Low\\"}]}"
                      }]
                    }
                  }]
                }
                """;

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(json);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(resp200);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response.totalPotentialReductionKg()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(response.totalPotentialReductionPercentage()).isEqualByComparingTo(new BigDecimal("0.0"));
        assertThat(response.recommendations().get(0).estimatedPotentialReductionKg()).isEqualByComparingTo(new BigDecimal("0.00"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getRecommendations_reductionExceedingTotalEmissions_capsAtTotalEmissions() throws Exception {
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(testUser));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(101L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(mockLogs);

        ReflectionTestUtils.setField(recommendationService, "geminiApiKey", "test-key");

        String json = """
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "text": "{\\"summary\\": \\"Over-estimated savings.\\", \\"totalPotentialReductionKg\\": 120.0, \\"totalPotentialReductionPercentage\\": 150.0, \\"recommendations\\": []}"
                      }]
                    }
                  }]
                }
                """;

        HttpResponse<String> resp200 = mock(HttpResponse.class);
        when(resp200.statusCode()).thenReturn(200);
        when(resp200.body()).thenReturn(json);
        when(resp200.headers()).thenReturn(HttpHeaders.of(Map.of(), (k, v) -> true));
        when(mockHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(resp200);

        RecommendationSummaryResponse response = recommendationService.getRecommendations(USER_EMAIL, true);

        assertThat(response.totalEmissionsKg()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(response.totalPotentialReductionKg()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(response.totalPotentialReductionPercentage()).isEqualByComparingTo(new BigDecimal("100.0"));
        assertThat(response.totalEmissionsKg().subtract(response.totalPotentialReductionKg()))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }
}
