package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.dto.AnalyticsResponse;
import com.carbon.carbondet.dto.ChatbotMessageRequest.ConversationTurn;
import com.carbon.carbondet.dto.DashboardResponse;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.ChatbotIntent;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.ChatbotContextService.PersonalContextResult;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ChatbotQueryParserTest {

    private static final ZoneId SYSTEM_ZONE = ZoneId.systemDefault();
    private static final LocalDate FIXED_TODAY = LocalDate.of(2026, 12, 10);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(FIXED_TODAY.atStartOfDay(SYSTEM_ZONE).toInstant(), SYSTEM_ZONE);

    private ChatbotQueryParser parser;
    private ChatbotIntentClassifier classifier;

    @BeforeEach
    void setUp() {
        parser = new ChatbotQueryParser(FIXED_CLOCK);
        classifier = new ChatbotIntentClassifier(parser);
    }

    @Nested
    @DisplayName("Single and multi-date parsing")
    class DateParsingTests {

        @Test
        void parsesSingleMonthFirstDateAndCategory() {
            ParsedQuery parsed = parser.parse("What food activities did I log on December 9?", List.of());

            assertThat(parsed.requestedDates()).containsExactly(LocalDate.of(2026, 12, 9));
            assertThat(parsed.hasSpecificDates()).isTrue();
            assertThat(parsed.hasDateRange()).isFalse();
            assertThat(parsed.categories()).containsExactly("FOOD");
            assertThat(parsed.inheritedDateFromHistory()).isFalse();
            assertThat(parsed.inheritedCategoryFromHistory()).isFalse();
        }

        @Test
        void parsesMonthFirstMultiDateWithAnd() {
            ParsedQuery parsed = parser.parse("What were my food emissions on December 7 and 9?", List.of());

            assertThat(parsed.requestedDates()).containsExactly(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 9)
            );
            assertThat(parsed.categories()).containsExactly("FOOD");
        }

        @Test
        void parsesAbbreviatedMonthCommaAndThreeDates() {
            ParsedQuery parsed = parser.parse("Dec 7, 9, and 10", List.of());

            assertThat(parsed.requestedDates()).containsExactly(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 9),
                    LocalDate.of(2026, 12, 10)
            );
        }

        @Test
        void parsesDayFirstMultiDate() {
            ParsedQuery parsed = parser.parse("7 and 9 December", List.of());

            assertThat(parsed.requestedDates()).containsExactly(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 9)
            );
        }

        @Test
        void parsesIsoMultiDate() {
            ParsedQuery parsed = parser.parse("2026-12-07 and 2026-12-09", List.of());

            assertThat(parsed.requestedDates()).containsExactly(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 9)
            );
        }

        @Test
        void parsesOrdinalDatesWithExplicitYearAndNumericDates() {
            ParsedQuery ordinal = parser.parse("Show logs for December 7th and December 9th, 2026", List.of());
            assertThat(ordinal.requestedDates()).containsExactly(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 9)
            );

            ParsedQuery numeric = parser.parse("Show logs for 07/12/2026 and 09/12/2026", List.of());
            assertThat(numeric.requestedDates()).containsExactly(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 9)
            );
        }

        @Test
        void parsesExplicitDateRange() {
            ParsedQuery hyphenRange = parser.parse("Show my food logs for December 7 - 9", List.of());
            assertThat(hyphenRange.hasDateRange()).isTrue();
            assertThat(hyphenRange.rangeFrom()).isEqualTo(LocalDate.of(2026, 12, 7));
            assertThat(hyphenRange.rangeTo()).isEqualTo(LocalDate.of(2026, 12, 9));
            assertThat(hyphenRange.categories()).containsExactly("FOOD");
        }
    }

    @Nested
    @DisplayName("Month/year, relative dates, and smart year inference")
    class RelativeAndMonthYearTests {

        @Test
        void parsesThisMonthWithCategory() {
            ParsedQuery parsed = parser.parse("How much did I emit from food this month?", List.of());

            assertThat(parsed.hasDateRange()).isTrue();
            assertThat(parsed.rangeFrom()).isEqualTo(LocalDate.of(2026, 12, 1));
            assertThat(parsed.rangeTo()).isEqualTo(LocalDate.of(2026, 12, 10));
            assertThat(parsed.categories()).containsExactly("FOOD");
        }

        @Test
        void parsesYesterday() {
            ParsedQuery parsed = parser.parse("What activities did I log yesterday?", List.of());

            assertThat(parsed.requestedDates()).containsExactly(LocalDate.of(2026, 12, 9));
            assertThat(parsed.hasDateRange()).isFalse();
        }

        @Test
        void parsesLastSevenDaysWordNumber() {
            ParsedQuery parsed = parser.parse("Show my emissions for the last seven days.", List.of());

            assertThat(parsed.hasDateRange()).isTrue();
            assertThat(parsed.rangeFrom()).isEqualTo(LocalDate.of(2026, 12, 4));
            assertThat(parsed.rangeTo()).isEqualTo(LocalDate.of(2026, 12, 10));
        }

        @Test
        void parsesThisWeekLastWeekAndLastMonth() {
            ParsedQuery thisWeek = parser.parse("What did I emit this week?", List.of());
            assertThat(thisWeek.rangeFrom()).isEqualTo(LocalDate.of(2026, 12, 7));
            assertThat(thisWeek.rangeTo()).isEqualTo(LocalDate.of(2026, 12, 10));

            ParsedQuery lastWeek = parser.parse("What did I emit last week?", List.of());
            assertThat(lastWeek.rangeFrom()).isEqualTo(LocalDate.of(2026, 11, 30));
            assertThat(lastWeek.rangeTo()).isEqualTo(LocalDate.of(2026, 12, 6));

            ParsedQuery lastMonth = parser.parse("What did I emit last month?", List.of());
            assertThat(lastMonth.rangeFrom()).isEqualTo(LocalDate.of(2026, 11, 1));
            assertThat(lastMonth.rangeTo()).isEqualTo(LocalDate.of(2026, 11, 30));
        }

        @Test
        void parsesExplicitMonthYearCappedAtToday() {
            ParsedQuery parsed = parser.parse("Show my emissions for December 2026", List.of());

            assertThat(parsed.hasDateRange()).isTrue();
            assertThat(parsed.rangeFrom()).isEqualTo(LocalDate.of(2026, 12, 1));
            assertThat(parsed.rangeTo()).isEqualTo(LocalDate.of(2026, 12, 10));
        }

        @Test
        void infersPreviousYearWhenMonthAndDayAreInFutureRelativeToToday() {
            Clock juneClock = Clock.fixed(
                    LocalDate.of(2026, 6, 15).atStartOfDay(SYSTEM_ZONE).toInstant(),
                    SYSTEM_ZONE);
            ChatbotQueryParser juneParser = new ChatbotQueryParser(juneClock);

            ParsedQuery futureDecemberDates = juneParser.parse(
                    "What were my food emissions on December 7 and 9?", List.of());
            assertThat(futureDecemberDates.requestedDates()).containsExactly(
                    LocalDate.of(2025, 12, 7),
                    LocalDate.of(2025, 12, 9)
            );

            ParsedQuery pastAprilDate = juneParser.parse("What food did I log on April 5?", List.of());
            assertThat(pastAprilDate.requestedDates()).containsExactly(LocalDate.of(2026, 4, 5));

            ParsedQuery futureNovemberMonth = juneParser.parse("Show my emissions in November", List.of());
            assertThat(futureNovemberMonth.rangeFrom()).isEqualTo(LocalDate.of(2025, 11, 1));
            assertThat(futureNovemberMonth.rangeTo()).isEqualTo(LocalDate.of(2025, 11, 30));
        }
    }

    @Nested
    @DisplayName("Follow-up carry-over, category comparison, and activity keywords")
    class FollowUpAndActivityTests {

        @Test
        void carriesOverCategoryAndResolvesPreviousDayAfterSpecificDate() {
            List<ConversationTurn> history = List.of(
                    new ConversationTurn("user", "What food activities did I log on December 9?"),
                    new ConversationTurn("assistant", "On 2026-12-09 you logged beef_meal and fish_meal.")
            );

            ParsedQuery parsed = parser.parse("What about the previous day?", history);

            assertThat(parsed.requestedDates()).containsExactly(LocalDate.of(2026, 12, 8));
            assertThat(parsed.categories()).containsExactly("FOOD");
            assertThat(parsed.inheritedDateFromHistory()).isFalse();
            assertThat(parsed.inheritedCategoryFromHistory()).isTrue();
        }

        @Test
        void carriesOverCategoryForBareDateFollowUp() {
            List<ConversationTurn> history = List.of(
                    new ConversationTurn("user", "How much did I emit from food this month?"),
                    new ConversationTurn("assistant", "Your food emissions this month are 21.30 kg CO2e.")
            );

            ParsedQuery parsed = parser.parse("What about December 9?", history);

            assertThat(parsed.requestedDates()).containsExactly(LocalDate.of(2026, 12, 9));
            assertThat(parsed.categories()).containsExactly("FOOD");
            assertThat(parsed.inheritedDateFromHistory()).isFalse();
            assertThat(parsed.inheritedCategoryFromHistory()).isTrue();
        }

        @Test
        void extractsMultipleCategoriesForComparison() {
            ParsedQuery parsed = parser.parse("Compare my transportation and food emissions.", List.of());

            assertThat(parsed.categories()).containsExactlyInAnyOrder("TRANSPORTATION", "FOOD");
        }

        @Test
        void extractsSpecificCanonicalActivityKeywordForBeefMeal() {
            ParsedQuery parsed = parser.parse("How much CO2 did my beef meal generate?", List.of());

            assertThat(parsed.categories()).containsExactly("FOOD");
            assertThat(parsed.activityKeywords()).contains("beef_meal");
        }

        @Test
        void disambiguatesFoodCompostAsWasteRatherThanFood() {
            ParsedQuery parsed = parser.parse("How much did my food compost save?", List.of());

            assertThat(parsed.categories()).containsExactly("WASTE");
            assertThat(parsed.activityKeywords()).contains("food_compost");
        }
    }

    @Nested
    @DisplayName("Intent classification audit")
    class IntentClassificationTests {

        @Test
        void classifiesPersonalActivityAndEmissionQueriesAccurately() {
            assertThat(classifier.classify("What food activities did I log on December 9?", List.of()))
                    .isEqualTo(ChatbotIntent.PERSONAL_ACTIVITY);

            assertThat(classifier.classify("What were my food emissions on December 7 and 9?", List.of()))
                    .isEqualTo(ChatbotIntent.PERSONAL_EMISSION);

            assertThat(classifier.classify("How much did I emit from food this month?", List.of()))
                    .isEqualTo(ChatbotIntent.PERSONAL_EMISSION);

            assertThat(classifier.classify("How much CO2 did my beef meal generate?", List.of()))
                    .isEqualTo(ChatbotIntent.PERSONAL_EMISSION);
        }

        @Test
        void classifiesComparisonGeneralAndAppHelpQueriesAccurately() {
            assertThat(classifier.classify("Compare my transportation and food emissions.", List.of()))
                    .isEqualTo(ChatbotIntent.PERSONAL_COMPARISON);

            assertThat(classifier.classify("How does beef consumption affect climate change?", List.of()))
                    .isEqualTo(ChatbotIntent.GENERAL_SUSTAINABILITY);

            assertThat(classifier.classify("What is the advantage of this Carbon Tracker?", List.of()))
                    .isEqualTo(ChatbotIntent.APP_HELP);
        }

        @Test
        void inheritsPersonalIntentOnPreviousDayFollowUp() {
            List<ConversationTurn> activityHistory = List.of(
                    new ConversationTurn("user", "What food activities did I log on December 9?"),
                    new ConversationTurn("assistant", "You logged beef_meal and fish_meal on 2026-12-09.")
            );
            assertThat(classifier.classify("What about the previous day?", activityHistory))
                    .isEqualTo(ChatbotIntent.PERSONAL_ACTIVITY);

            List<ConversationTurn> emissionHistory = List.of(
                    new ConversationTurn("user", "What were my food emissions on December 9?"),
                    new ConversationTurn("assistant", "Your food emissions on 2026-12-09 were 8.30 kg CO2e.")
            );
            assertThat(classifier.classify("What about the previous day?", emissionHistory))
                    .isEqualTo(ChatbotIntent.PERSONAL_EMISSION);

            assertThat(classifier.classify("What about December 9?", emissionHistory))
                    .isEqualTo(ChatbotIntent.PERSONAL_EMISSION);
        }
    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    @DisplayName("ChatbotContextService DB failure vs zero-record distinction")
    class ContextServiceFailureVsEmptyTests {

        private static final String EMAIL = "alice@carbon.local";

        @Mock
        private DashboardService dashboardService;
        @Mock
        private AnalyticsService analyticsService;
        @Mock
        private ActivityService activityService;
        @Mock
        private GoalService goalService;
        @Mock
        private ActivityLogRepository activityLogRepository;
        @Mock
        private UserRepository userRepository;

        private ChatbotContextService contextService;
        private User user;

        @BeforeEach
        void initService() {
            contextService = new ChatbotContextService(
                    dashboardService,
                    analyticsService,
                    activityService,
                    goalService,
                    activityLogRepository,
                    userRepository,
                    FIXED_CLOCK
            );
            user = new User();
            user.setId(42L);
            user.setEmail(EMAIL);
            user.setRole(Role.USER);
            user.setPreferredLanguage("en");
        }

        @Test
        void returnsFailureResultWhenDatabaseLookupThrows() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(dashboardService.get(EMAIL))
                    .thenThrow(new DataAccessResourceFailureException("Simulated connection pool exhaustion"));

            ParsedQuery query = parser.parse("What food activities did I log on December 9?", List.of());
            PersonalContextResult result = contextService.buildPersonalContext(
                    EMAIL, ChatbotIntent.PERSONAL_ACTIVITY, query);

            assertThat(result.success()).isFalse();
            assertThat(result.contextText()).isNull();
            assertThat(result.errorCode()).isEqualTo("DATA_RETRIEVAL_FAILED");
        }

        @Test
        void returnsFailureResultWhenActivityServiceThrows() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(dashboardService.get(EMAIL)).thenReturn(new DashboardResponse(
                    new BigDecimal("8.30"), BigDecimal.ZERO, new BigDecimal("8.30"), new BigDecimal("8.30"),
                    new LinkedHashMap<>(Map.of("FOOD", new BigDecimal("8.30"))), List.of(), 1L, new BigDecimal("8.30")
            ));
            when(activityService.findAll(eq(EMAIL), any(), any(), eq("FOOD")))
                    .thenThrow(new RuntimeException("Simulated query timeout"));

            ParsedQuery query = parser.parse("What food activities did I log on December 9?", List.of());
            PersonalContextResult result = contextService.buildPersonalContext(
                    EMAIL, ChatbotIntent.PERSONAL_ACTIVITY, query);

            assertThat(result.success()).isFalse();
            assertThat(result.contextText()).isNull();
            assertThat(result.errorCode()).isEqualTo("DATA_RETRIEVAL_FAILED");
        }

        @Test
        void returnsExplicitZeroRecordBreakdownWhenDateHasNoLogs() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(dashboardService.get(EMAIL)).thenReturn(new DashboardResponse(
                    new BigDecimal("8.30"), BigDecimal.ZERO, new BigDecimal("8.30"), new BigDecimal("8.30"),
                    new LinkedHashMap<>(Map.of("FOOD", new BigDecimal("8.30"))), List.of(), 2L, new BigDecimal("4.15")
            ));
            ActivityResponse dec9Beef = new ActivityResponse(
                    1L, "FOOD", "beef_meal", new BigDecimal("1"), "meals",
                    LocalDate.of(2026, 12, 9), new BigDecimal("6.50"), new BigDecimal("6.50")
            );
            when(activityService.findAll(eq(EMAIL), eq(LocalDate.of(2026, 12, 8)), eq(LocalDate.of(2026, 12, 9)), eq("FOOD")))
                    .thenReturn(List.of(dec9Beef));
            when(activityService.findAll(EMAIL, null, null, null)).thenReturn(List.of(dec9Beef));
            when(analyticsService.get(eq(EMAIL), any(), any())).thenReturn(
                    new AnalyticsResponse(FIXED_TODAY.minusDays(13), FIXED_TODAY, List.of(), List.of(), List.of(), List.of())
            );

            ParsedQuery query = parser.parse("What food activities did I log on December 8 and 9?", List.of());
            PersonalContextResult result = contextService.buildPersonalContext(
                    EMAIL, ChatbotIntent.PERSONAL_ACTIVITY, query);

            assertThat(result.success()).isTrue();
            assertThat(result.errorCode()).isNull();
            assertThat(result.matchingRecordCount()).isEqualTo(1);
            assertThat(result.contextText())
                    .contains("2026-12-08: total_kg_co2e=0.00 | matching_records=0 | NONE (0 matching records found for this date)")
                    .contains("2026-12-09: total_kg_co2e=6.50 | matching_records=1")
                    .contains("beef_meal (Beef / Lamb Meal)");
        }
    }
}
