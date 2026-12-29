package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.RecommendationHistorySummaryResponse;
import com.carbon.carbondet.dto.RecommendationItemResponse;
import com.carbon.carbondet.dto.RecommendationOverviewResponse;
import com.carbon.carbondet.dto.RecommendationSummaryResponse;
import com.carbon.carbondet.dto.TopActivityCategoryResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.RecommendationHistory;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.RecommendationHistoryRepository;
import com.carbon.carbondet.repository.UserRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

@Service
public class RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);

    private final ActivityLogRepository activityRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final RecommendationHistoryRepository recommendationHistoryRepository;

    @Value("${gemini.api.key:}")
    private String geminiApiKey;

    @Value("${gemini.model:gemini-3.1-flash-lite}")
    private String configuredModel;

    @Value("${gemini.fallback-models:gemini-3.5-flash-lite,gemini-flash-lite-latest,gemini-3.5-flash,gemini-flash-latest}")
    private String configuredFallbacks;

    @Value("${gemini.timeout-seconds:30}")
    private int timeoutSeconds = 30;

    @Value("${gemini.max-retries:3}")
    private int maxRetries = 3;

    private static final Map<String, String> SUPPORTED_LANG_NAMES = Map.ofEntries(
            Map.entry("en", "English"),
            Map.entry("ta", "Tamil"),
            Map.entry("hi", "Hindi"),
            Map.entry("te", "Telugu"),
            Map.entry("ml", "Malayalam"),
            Map.entry("kn", "Kannada"),
            Map.entry("bn", "Bengali"),
            Map.entry("mr", "Marathi"),
            Map.entry("gu", "Gujarati"),
            Map.entry("pa", "Punjabi"),
            Map.entry("ur", "Urdu"),
            Map.entry("or", "Odia")
    );

    private static final Map<String, String> NO_ACTIVITIES_MESSAGES = Map.ofEntries(
            Map.entry("en", "No activities logged in the last 30 days. Log your daily activities (transportation, energy, food, waste, shopping) to receive personalized AI reduction recommendations!"),
            Map.entry("ta", "கடந்த 30 நாட்களில் எந்தச் செயல்பாடுகளும் பதிவு செய்யப்படவில்லை. தனிப்பயனாக்கப்பட்ட AI குறைப்புப் பரிந்துரைகளைப் பெற உங்கள் தினசரி செயல்பாடுகளைப் பதிவுசெய்யவும்!"),
            Map.entry("hi", "पिछले 30 दिनों में कोई गतिविधि दर्ज नहीं की गई है। व्यक्तिगत एआई कटौती अनुशंसाएं प्राप्त करने के लिए अपनी दैनिक गतिविधियां दर्ज करें!"),
            Map.entry("te", "గత 30 రోజుల్లో ఎటువంటి కార్యకలాపాలు నమోదు కాలేదు. వ్యక్తిగతీకరించిన AI తగ్గింపు సిఫార్సులను పొందడానికి మీ రోజువారీ కార్యకలాపాలను నమోదు చేయండి!"),
            Map.entry("ml", "കഴിഞ്ഞ 30 ദിവസങ്ങളിൽ പ്രവർത്തനങ്ങളൊന്നും രേഖപ്പെടുത്തിയിട്ടില്ല. വ്യക്തിഗത AI ശുപാർശകൾ ലഭിക്കുന്നതിന് നിങ്ങളുടെ ദൈനംദിന പ്രവർത്തനങ്ങൾ രേഖപ്പെടുത്തുക!"),
            Map.entry("kn", "ಕಳೆದ 30 ದಿನಗಳಲ್ಲಿ ಯಾವುದೇ ಚಟುವಟಿಕೆಗಳನ್ನು ದಾಖಲಿಸಲಾಗಿಲ್ಲ. ವೈಯಕ್ತಿಕಗೊಳಿಸಿದ AI ಕಡಿತ ಶಿಫಾರಸುಗಳನ್ನು ಪಡೆಯಲು ನಿಮ್ಮ ದೈನಂದಿನ ಚಟುವಟಿಕೆಗಳನ್ನು ದಾಖಲಿಸಿ!"),
            Map.entry("bn", "গত ৩০ দিনে কোনো কার্যকলাপ লগ করা হয়নি। ব্যক্তিগতকৃত AI সুপারিশ পেতে আপনার দৈনন্দিন কার্যকলাপ লগ করুন!"),
            Map.entry("mr", "मागील ३० दिवसांत कोणतेही उपक्रम नोंदवले गेले नाहीत. वैयक्तिकृत AI शिफारशी मिळवण्यासाठी तुमचे दैनिक उपक्रम नोंदवा!"),
            Map.entry("gu", "છેલ્લા ૩૦ દિવસમાં કોઈ પ્રવૃત્તિ નોંધાઈ નથી. વ્યક્તિગત AI ભલામણો મેળવવા માટે તમારી દૈનિક પ્રવૃત્તિઓ નોંધી લો!"),
            Map.entry("pa", "ਪਿਛਲੇ 30 ਦਿਨਾਂ ਵਿੱਚ ਕੋਈ ਗਤੀਵਿਧੀ ਦਰਜ ਨਹੀਂ ਕੀਤੀ ਗਈ। ਨਿੱਜੀ AI ਸਿਫ਼ਾਰਸ਼ਾਂ ਪ੍ਰਾਪਤ ਕਰਨ ਲਈ ਆਪਣੀਆਂ ਰੋਜ਼ਾਨਾ ਗਤੀਵਿਧੀਆਂ ਦਰਜ ਕਰੋ!"),
            Map.entry("ur", "گزشتہ 30 دنوں میں کوئی سرگرمی درج نہیں کی گئی۔ ذاتی نوعیت کی AI سفارشات حاصل کرنے کے لیے اپنی روزانہ کی سرگرمیاں درج کریں!"),
            Map.entry("or", "ଗତ ୩୦ ଦିନରେ କୌଣସି କାର୍ଯ୍ୟକଳାପ ଲଗ୍ ହୋଇନାହିଁ। ବ୍ୟକ୍ତିଗତ AI ହ୍ରାସ ପରାମର୍ଶ ପାଇବାକୁ ଆପଣଙ୍କର ଦୈନିକ କାର୍ଯ୍ୟକଳାପ ଲଗ୍ କରନ୍ତୁ!")
    );

    private static final Map<String, String> API_KEY_MISSING_MESSAGES = Map.ofEntries(
            Map.entry("en", "Gemini API key is not configured on the backend. Displaying your actual 30-day activity emission analysis."),
            Map.entry("ta", "பின்தளத்தில் Gemini API விசை கட்டமைக்கப்படவில்லை. உங்கள் உண்மையான 30 நாள் செயல்பாட்டு உமிழ்வு பகுப்பாய்வு காட்டப்படுகிறது."),
            Map.entry("hi", "बैकएंड पर Gemini API कुंजी कॉन्फ़िगर नहीं है। आपका वास्तविक 30-दिवसीय गतिविधि उत्सर्जन विश्लेषण प्रदर्शित किया जा रहा है।"),
            Map.entry("te", "బ్యాకెండ్‌లో Gemini API కీ కాన్ఫిగర్ చేయబడలేదు. మీ వాస్తవ 30 రోజుల కార్యాచరణ ఉద్గారాల విశ్లేషణ ప్రదర్శించబడుతోంది."),
            Map.entry("ml", "ബാക്കെൻഡിൽ Gemini API കീ ക്രമീകരിച്ചിട്ടില്ല. നിങ്ങളുടെ യഥാർത്ഥ 30 ദിവസത്തെ പ്രവർത്തന ഉദ്‌വമന വിശകലനം പ്രദർശിപ്പിക്കുന്നു."),
            Map.entry("kn", "ಬ್ಯಾಕೆಂಡ್‌ನಲ್ಲಿ Gemini API ಕೀಲಿಯನ್ನು ಕಾನ್ಫಿಗರ್ ಮಾಡಲಾಗಿಲ್ಲ. ನಿಮ್ಮ ನೈಜ 30 ದಿನಗಳ ಚಟುವಟಿಕೆ ಹೊರಸೂಸುವಿಕೆ ವಿಶ್ಲೇಷಣೆಯನ್ನು ಪ್ರದರ್ಶಿಸಲಾಗುತ್ತಿದೆ."),
            Map.entry("bn", "ব্যাকএন্ডে Gemini API কী কনফিগার করা নেই। আপনার প্রকৃত ৩০ দিনের কার্যকলাপ নির্গমন বিশ্লেষণ প্রদর্শিত হচ্ছে।"),
            Map.entry("mr", "बॅकएंडवर Gemini API की कॉन्फिगर केलेली नाही. तुमचे वास्तविक ३० दिवसांचे क्रियाकलाप उत्सर्जन विश्लेषण प्रदर्शित केले जात आहे."),
            Map.entry("gu", "બેકએન્ડ પર Gemini API કી ગોઠવેલ નથી. તમારું વાસ્તવિક ૩૦ દિવસનું પ્રવૃત્તિ ઉત્સર્જન વિશ્લેષણ પ્રદર્શિત થઈ રહ્યું છે."),
            Map.entry("pa", "ਬੈਕਐਂਡ 'ਤੇ Gemini API ਕੁੰਜੀ ਕੌਂਫਿਗਰ ਨਹੀਂ ਕੀਤੀ ਗਈ। ਤੁਹਾਡਾ ਅਸਲ 30-ਦਿਨਾਂ ਦਾ ਗਤੀਵਿਧੀ ਨਿਕਾਸ ਵਿਸ਼ਲੇਸ਼ਣ ਦਿਖਾਇਆ ਜਾ ਰਿਹਾ ਹੈ।"),
            Map.entry("ur", "بیک اینڈ پر Gemini API کلید ترتیب نہیں دی گئی۔ آپ کا 30 دن کی سرگرمی کا اصل اخراج کا تجزیہ دکھایا جا رہا ہے۔"),
            Map.entry("or", "ବ୍ୟାକଏଣ୍ଡରେ Gemini API କୀ କନଫିଗର୍ ହୋଇନାହିଁ। ଆପଣଙ୍କର ପ୍ରକୃତ ୩୦ ଦିନର କାର୍ଯ୍ୟକଳାପ ନିର୍ଗମନ ବିଶ୍ଳେଷଣ ପ୍ରଦର୍ଶିତ ହେଉଛି।")
    );

    private static final Map<String, String> AI_UNAVAILABLE_MESSAGES = Map.ofEntries(
            Map.entry("en", "AI service is temporarily busy. Please try again."),
            Map.entry("ta", "AI சேவை தற்காலிகமாக பிஸியாக உள்ளது. மீண்டும் முயற்சிக்கவும்."),
            Map.entry("hi", "एआई सेवा अस्थायी रूप से व्यस्त है। कृपया पुन: प्रयास करें।"),
            Map.entry("te", "AI సేవ తాత్కాలికంగా బిజీగా ఉంది. దయచేసి మళ్లీ ప్రయత్నించండి."),
            Map.entry("ml", "AI സേവനം താൽക്കാലികമായി തിരക്കിലാണ്. ദയവായി വീണ്ടും ശ്രമിക്കുക."),
            Map.entry("kn", "AI ಸೇವೆಯು ತಾತ್ಕಾಲಿಕವಾಗಿ ಕಾರ್ಯನಿರತವಾಗಿದೆ. ದಯವಿಟ್ಟು ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ."),
            Map.entry("bn", "এআই পরিষেবা সাময়িকভাবে ব্যস্ত। অনুগ্রহ করে আবার চেষ্টা করুন।"),
            Map.entry("mr", "एआय सेवा तात्पुरती व्यस्त आहे. कृपया पुन्हा प्रयत्न करा."),
            Map.entry("gu", "AI સેવા અસ્થાયી રૂપે વ્યસ્ત છે. કૃપા કરીને ફરી પ્રયાસ કરો."),
            Map.entry("pa", "AI ਸੇਵਾ ਅਸਥਾਈ ਤੌਰ 'ਤੇ ਰੁੱਝੀ ਹੋਈ ਹੈ। ਕਿਰਪਾ ਕਰਕੇ ਦੁਬਾਰਾ ਕੋਸ਼ਿਸ਼ ਕਰੋ।"),
            Map.entry("ur", "AI سروس عارضی طور پر مصروف ہے۔ براہ کرم دوبارہ کوشش کریں۔"),
            Map.entry("or", "AI ସେବା ଅସ୍ଥାୟୀ ଭାବରେ ବ୍ୟସ୍ତ ଅଛି। ଦୟାକରି ପୁନର୍ବାର ଚେଷ୍ଟା କରନ୍ତୁ।")
    );

    public record CacheKey(Long userId, String language) {}
    public record CachedRecommendation(RecommendationSummaryResponse response, Instant cachedAt) {}
    public record GeminiHttpResult(boolean isSuccess, int statusCode, String body, String errorMessage, long retryAfterSeconds) {}

    private final ConcurrentMap<CacheKey, CachedRecommendation> recommendationCache =
            com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
                    .maximumSize(500)
                    .expireAfterWrite(Duration.ofMinutes(30))
                    .<CacheKey, CachedRecommendation>build()
                    .asMap();
    private final ConcurrentMap<Long, java.util.concurrent.CompletableFuture<RecommendationSummaryResponse>> activeGenerations = new ConcurrentHashMap<>();

    @Autowired
    public RecommendationService(
            ActivityLogRepository activityRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper,
            RecommendationHistoryRepository recommendationHistoryRepository) {
        this(activityRepository, userRepository, objectMapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build(), recommendationHistoryRepository);
    }

    public RecommendationService(
            ActivityLogRepository activityRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper,
            HttpClient httpClient,
            RecommendationHistoryRepository recommendationHistoryRepository) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient != null ? httpClient : HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.recommendationHistoryRepository = recommendationHistoryRepository;
    }

    // Overload for backward compatibility with unit tests
    public RecommendationService(
            ActivityLogRepository activityRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper,
            HttpClient httpClient) {
        this(activityRepository, userRepository, objectMapper, httpClient, null);
    }

    public void evictUserCache(Long userId) {
        if (userId != null) {
            recommendationCache.keySet().removeIf(k -> Objects.equals(k.userId(), userId));
            log.debug("Evicted recommendations cache for user {}", userId);
        }
    }

    public String normalizeLanguage(String lang) {
        if (lang == null || lang.isBlank()) {
            return "en";
        }
        String clean = lang.trim().toLowerCase();
        if (clean.contains("-")) {
            clean = clean.split("-")[0];
        }
        if (clean.contains("_")) {
            clean = clean.split("_")[0];
        }
        return SUPPORTED_LANG_NAMES.containsKey(clean) ? clean : "en";
    }

    public List<String> getModelsToTry() {
        Set<String> uniqueModels = new LinkedHashSet<>();
        if (configuredModel != null && !configuredModel.isBlank()) {
            uniqueModels.add(configuredModel.trim());
        }
        if (configuredFallbacks != null && !configuredFallbacks.isBlank()) {
            for (String model : configuredFallbacks.split(",")) {
                String clean = model.trim();
                if (!clean.isBlank()) {
                    uniqueModels.add(clean);
                }
            }
        }
        // Safety fallbacks if empty
        if (uniqueModels.isEmpty()) {
            uniqueModels.add("gemini-3.1-flash-lite");
            uniqueModels.add("gemini-3.5-flash-lite");
            uniqueModels.add("gemini-flash-lite-latest");
        }
        return new ArrayList<>(uniqueModels);
    }

    public RecommendationSummaryResponse getRecommendations(String email, boolean forceRegenerate) {
        return getRecommendations(email, forceRegenerate, "en");
    }

    public RecommendationSummaryResponse getRecommendations(String email, boolean forceRegenerate, String lang) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Long userId = user.getId();
        String normalizedLang = normalizeLanguage(lang);

        CacheKey cacheKey = new CacheKey(userId, normalizedLang);

        if (!forceRegenerate) {
            CachedRecommendation cached = recommendationCache.get(cacheKey);
            if (cached != null && Instant.now().isBefore(cached.cachedAt().plus(Duration.ofHours(24)))) {
                log.debug("Returning cached AI recommendations for user {} in language {}", userId, normalizedLang);
                return cached.response();
            }
        }

        // Concurrency guard: deduplicate simultaneous generation requests for the same user
        java.util.concurrent.CompletableFuture<RecommendationSummaryResponse> newFuture = new java.util.concurrent.CompletableFuture<>();
        java.util.concurrent.CompletableFuture<RecommendationSummaryResponse> existing = activeGenerations.putIfAbsent(userId, newFuture);
        if (existing != null) {
            log.info("Concurrent recommendation generation request for user {}. Joining in-flight generation task.", userId);
            try {
                return existing.join();
            } catch (Exception e) {
                log.warn("In-flight generation for user {} failed, proceeding with fresh attempt: {}", userId, e.getMessage());
            }
        }

        try {
            RecommendationSummaryResponse response = doGenerateRecommendations(user, normalizedLang, cacheKey);
            newFuture.complete(response);
            return response;
        } catch (Throwable t) {
            newFuture.completeExceptionally(t);
            if (t instanceof ResponseStatusException rse) throw rse;
            if (t instanceof RuntimeException re) throw re;
            throw new RuntimeException(t);
        } finally {
            activeGenerations.remove(userId, newFuture);
        }
    }

    private RecommendationSummaryResponse doGenerateRecommendations(User user, String normalizedLang, CacheKey cacheKey) {
        Long userId = user.getId();
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(30);

        List<ActivityLog> logs = activityRepository
                .findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, startDate, endDate);

        if (logs.isEmpty()) {
            String emptyMessage = NO_ACTIVITIES_MESSAGES.getOrDefault(
                    normalizedLang,
                    NO_ACTIVITIES_MESSAGES.get("en")
            );

            RecommendationSummaryResponse emptyResponse = new RecommendationSummaryResponse(
                    startDate,
                    endDate,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    0,
                    List.of(),
                    List.of(),
                    emptyMessage,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
                    true,
                    "NO_ACTIVITIES",
                    OffsetDateTime.now()
            );
            recommendationCache.put(cacheKey, new CachedRecommendation(emptyResponse, Instant.now()));
            return emptyResponse;
        }

        BigDecimal totalEmissions = logs.stream()
                .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        long totalActivities = logs.size();

        Map<String, List<ActivityLog>> byCategory = logs.stream()
                .collect(Collectors.groupingBy(l -> l.getCategory() != null ? l.getCategory().trim().toUpperCase() : "OTHER"));

        List<TopActivityCategoryResponse> allCategories = new ArrayList<>();
        for (Map.Entry<String, List<ActivityLog>> entry : byCategory.entrySet()) {
            String catName = entry.getKey();
            List<ActivityLog> catLogs = entry.getValue();

            BigDecimal catTotal = catLogs.stream()
                    .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);

            long catCount = catLogs.size();

            BigDecimal percentage = totalEmissions.compareTo(BigDecimal.ZERO) > 0
                    ? catTotal.multiply(BigDecimal.valueOf(100)).divide(totalEmissions, 1, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            Map<String, Long> activityCounts = catLogs.stream()
                    .map(l -> l.getActivityType() != null ? formatActivityTypeName(l.getActivityType()) : "Standard Activity")
                    .collect(Collectors.groupingBy(s -> s, Collectors.counting()));

            List<String> topActivities = activityCounts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .limit(4)
                    .map(e -> e.getKey() + " (" + e.getValue() + "x)")
                    .toList();

            allCategories.add(new TopActivityCategoryResponse(
                    catName,
                    catTotal,
                    catCount,
                    percentage,
                    topActivities
            ));
        }

        allCategories.sort(Comparator.comparing(TopActivityCategoryResponse::totalEmissionsKg).reversed());
        List<TopActivityCategoryResponse> topCategories = allCategories.stream().limit(3).toList();

        // Gemini AI generation with language specification and multi-model fallback retry loop
        RecommendationSummaryResponse response = generateAiRecommendations(
                startDate, endDate, totalEmissions, totalActivities, topCategories, logs, normalizedLang, userId, cacheKey);

        // Only cache successful recommendations or NO_ACTIVITIES for 24 hours.
        // Transient failures (AI_SERVICE_UNAVAILABLE) are not cached permanently so user retry succeeds immediately.
        if (response.aiAvailable() || "NO_ACTIVITIES".equals(response.statusMessage())) {
            recommendationCache.put(cacheKey, new CachedRecommendation(response, Instant.now()));
        }

        // Permanently persist successful recommendations into database
        if (response.aiAvailable() && response.recommendations() != null && !response.recommendations().isEmpty()) {
            saveRecommendationHistory(user, normalizedLang, response);
        }

        return response;
    }

    private String formatActivityTypeName(String rawType) {
        if (rawType == null) return "Activity";
        return Arrays.stream(rawType.replace('_', ' ').split("\\s+"))
                .map(w -> w.isEmpty() ? "" : Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase())
                .collect(Collectors.joining(" "));
    }

    private RecommendationSummaryResponse generateAiRecommendations(
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalEmissions,
            long totalActivities,
            List<TopActivityCategoryResponse> topCategories,
            List<ActivityLog> logs,
            String targetLang,
            Long userId,
            CacheKey cacheKey) {

        if (geminiApiKey == null || geminiApiKey.trim().isBlank()) {
            log.warn("Gemini API key is not configured.");
            String missingMsg = API_KEY_MISSING_MESSAGES.getOrDefault(targetLang, API_KEY_MISSING_MESSAGES.get("en"));
            return new RecommendationSummaryResponse(
                    startDate,
                    endDate,
                    totalEmissions,
                    totalActivities,
                    topCategories,
                    List.of(),
                    missingMsg,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
                    false,
                    "API_KEY_MISSING",
                    OffsetDateTime.now()
            );
        }

        StringBuilder categoriesPrompt = new StringBuilder();
        for (int i = 0; i < topCategories.size(); i++) {
            TopActivityCategoryResponse cat = topCategories.get(i);
            categoriesPrompt.append(i + 1).append(". Category: ").append(cat.category())
                    .append(" - Total: ").append(cat.totalEmissionsKg()).append(" kg CO2e (")
                    .append(cat.percentageOfTotal()).append("% of total) across ")
                    .append(cat.activityCount()).append(" logged activities.\n")
                    .append("   Dominant activities: ").append(String.join(", ", cat.topActivities())).append("\n");
        }

        String langName = SUPPORTED_LANG_NAMES.getOrDefault(targetLang, "English");
        String multilingualInstruction = "";
        if (!"en".equalsIgnoreCase(targetLang)) {
            multilingualInstruction = String.format("""

                    IMPORTANT MULTILINGUAL REQUIREMENT:
                    The selected response language is %s (language code: %s).
                    Write all user-facing recommendation content (specifically: "summary", "activityName", "emissionPattern", "action", and "rationale") strictly in %s.
                    Do not generate English explanations for user-facing texts.
                    Do not change numerical emission values or units.
                    Do not invent activities or emission measurements.
                    Return valid structured JSON following the exact schema.
                    Keep "difficulty" strictly as one of: "Easy", "Medium", "Hard".
                    Keep "impact" strictly as one of: "Low", "Medium", "High".
                    Keep "category" strictly matching the original uppercase category token.
                    """, langName, targetLang, langName);
        }

        String prompt = """
                You are an expert AI sustainability and carbon reduction consultant.
                Analyze the following user's real carbon emission activities from the last 30 days (from %s to %s).
                The user has logged %d activities totaling %s kg CO2e emissions.

                Top highest-emission categories:
                %s

                Generate personalized, realistic, and highly actionable emission reduction recommendations mapped specifically to each of the categories above.
                Requirements:
                - Address the specific habits, frequencies, and dominant activity types in each category.
                - For each category, provide practical steps the user can implement immediately.
                - Provide estimated potential CO2e reduction in kg and calculate difficulty and impact level.
                - All reduction values (totalPotentialReductionKg, totalPotentialReductionPercentage, estimatedPotentialReductionKg) must be non-negative numbers representing CO2e saved, never negative values.
                %s

                Return a valid JSON object strictly adhering to this schema:
                {
                  "summary": "2-3 sentences synthesizing the user's primary emission drivers and encouraging actionable changes.",
                  "totalPotentialReductionKg": 32.5,
                  "totalPotentialReductionPercentage": 24.0,
                  "recommendations": [
                    {
                      "category": "CATEGORY_NAME",
                      "activityName": "Clear short title of the targeted activity/habit",
                      "currentEmissionsKg": 50.0,
                      "emissionPattern": "Observation of usage pattern (e.g., frequent car commutes or high meat consumption)",
                      "action": "Specific, practical recommendation action",
                      "rationale": "Why this change reduces emissions effectively and realistic context",
                      "estimatedPotentialReductionKg": 15.0,
                      "difficulty": "Easy",
                      "impact": "High"
                    }
                  ]
                }

                Difficulty must be exactly one of: "Easy", "Medium", "Hard".
                Impact must be exactly one of: "Low", "Medium", "High".
                Category must match the uppercase category name provided.
                """.formatted(
                startDate,
                endDate,
                totalActivities,
                totalEmissions,
                categoriesPrompt.toString(),
                multilingualInstruction
        );

        List<String> modelsToTry = getModelsToTry();
        List<String> modelsAttempted = new ArrayList<>();
        String lastFailureReason = "No models available";
        int totalAttemptsAcrossModels = 0;

        for (int mIndex = 0; mIndex < modelsToTry.size(); mIndex++) {
            String model = modelsToTry.get(mIndex);
            modelsAttempted.add(model);
            boolean isLastModel = (mIndex == modelsToTry.size() - 1);

            // Bounded attempts: at most 2 attempts per model (1 initial + 1 retry) for 503; 1 attempt for 408 timeout
            int maxAttemptsForModel = Math.min(2, Math.max(1, maxRetries));

            for (int attempt = 1; attempt <= maxAttemptsForModel; attempt++) {
                totalAttemptsAcrossModels++;
                long startTime = System.currentTimeMillis();

                log.info("Gemini call initiated: model='{}', attempt={}/{}, language='{}', user={}",
                        model, attempt, maxAttemptsForModel, targetLang, userId);

                GeminiHttpResult result = executeGeminiRequest(model, prompt);
                long duration = System.currentTimeMillis() - startTime;

                if (result.isSuccess() && result.body() != null && !result.body().isBlank()) {
                    log.info("Gemini call succeeded: model='{}', attempt={}/{}, duration={}ms, language='{}', user={}, outcome=SUCCESS",
                            model, attempt, maxAttemptsForModel, duration, targetLang, userId);
                    return parseAiResponse(startDate, endDate, totalEmissions, totalActivities, topCategories, result.body());
                }

                int statusCode = result.statusCode();
                String errorBody = result.errorMessage();
                lastFailureReason = String.format("model '%s' (HTTP %d): %s", model, statusCode, summarizeError(errorBody));

                // 401 or 403: Invalid API key or permission denied across all models -> stop all attempts
                if (statusCode == 401 || statusCode == 403) {
                    log.error("Gemini authentication/permission failure on model '{}' (HTTP {} in {}ms): {}. Aborting further model attempts.",
                            model, statusCode, duration, maskApiKey(summarizeError(errorBody)));
                    mIndex = modelsToTry.size(); // break outer loop immediately
                    break;
                }

                // 400 or 404: Non-transient client error -> fail over to next model immediately without retry
                if (statusCode == 400 || statusCode == 404) {
                    log.warn("Gemini non-transient error on model '{}' (HTTP {} in {}ms): {}. Failing over to next fallback model.",
                            model, statusCode, duration, maskApiKey(summarizeError(errorBody)));
                    break;
                }

                // 408 Timeout: Do not retry the same timed-out model; fail over to next fallback model immediately
                if (statusCode == 408) {
                    log.warn("Gemini timeout on model '{}' after {}ms (attempt {}/{}). Failing over to next fallback model immediately.",
                            model, duration, attempt, maxAttemptsForModel);
                    break;
                }

                // Transient 503 Service Unavailable or 429 Rate Limit: retry with bounded backoff
                log.warn("Gemini transient error on model '{}' (HTTP {} in {}ms, attempt {}/{}): {}",
                        model, statusCode, duration, attempt, maxAttemptsForModel, maskApiKey(summarizeError(errorBody)));

                if (attempt < maxAttemptsForModel) {
                    long backoffMs = calculateBackoff(attempt, result.retryAfterSeconds());
                    log.info("Waiting {}ms before retry on model '{}' for user {}...", backoffMs, model, userId);
                    sleepQuietly(backoffMs);
                } else {
                    log.warn("Exhausted retries on model '{}' for user {}.", model, userId);
                }
            }

            if (!isLastModel && mIndex < modelsToTry.size() - 1) {
                String nextModel = modelsToTry.get(mIndex + 1);
                log.info("Failing over from model '{}' to next fallback model '{}' for user {}...", model, nextModel, userId);
            }
        }

        log.error("All Gemini model attempts ({}) failed after {} total attempts for user {} in language '{}'. Outcome=FAILED, finalFailureReason='{}'",
                modelsAttempted, totalAttemptsAcrossModels, userId, targetLang, maskApiKey(lastFailureReason));

        // If user already had a previously generated valid recommendation in cache or database history, preserve it
        RecommendationSummaryResponse existingValid = null;
        if (cacheKey != null) {
            CachedRecommendation existing = recommendationCache.get(cacheKey);
            if (existing != null && existing.response() != null && existing.response().aiAvailable() && !existing.response().recommendations().isEmpty()) {
                existingValid = existing.response();
            }
        }
        if (existingValid == null && recommendationHistoryRepository != null && userId != null) {
            Optional<RecommendationHistory> dbHistory = recommendationHistoryRepository
                    .findFirstByUserIdAndLanguageOrderByCreatedAtDesc(userId, targetLang)
                    .or(() -> recommendationHistoryRepository.findFirstByUserIdOrderByCreatedAtDesc(userId));
            if (dbHistory.isPresent()) {
                try {
                    RecommendationSummaryResponse fromDb = objectMapper.readValue(dbHistory.get().getPayloadJson(), RecommendationSummaryResponse.class);
                    if (fromDb != null && fromDb.aiAvailable() && fromDb.recommendations() != null && !fromDb.recommendations().isEmpty()) {
                        existingValid = fromDb;
                    }
                } catch (Exception e) {
                    log.warn("Could not read previous history for user {}: {}", userId, e.getMessage());
                }
            }
        }

        if (existingValid != null) {
            log.info("Preserving previously generated recommendations for user {} in language '{}'", userId, targetLang);
            return existingValid;
        }

        String unavailableMsg = AI_UNAVAILABLE_MESSAGES.getOrDefault(targetLang, AI_UNAVAILABLE_MESSAGES.get("en"));
        return new RecommendationSummaryResponse(
                startDate,
                endDate,
                totalEmissions,
                totalActivities,
                topCategories,
                List.of(),
                unavailableMsg,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
                false,
                "AI_SERVICE_UNAVAILABLE",
                OffsetDateTime.now()
        );
    }

    public String maskApiKey(String text) {
        if (text == null) return "";
        return text.replaceAll("(?i)(key|api_key|apiKey)=([^&\\s]+)", "$1=***");
    }

    public GeminiHttpResult executeGeminiRequest(String model, String prompt) {
        long start = System.currentTimeMillis();
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";

            Map<String, Object> textPart = Map.of("text", prompt);
            Map<String, Object> partsObj = Map.of("parts", List.of(textPart));
            Map<String, Object> genConfig = Map.of("responseMimeType", "application/json");
            Map<String, Object> requestBodyMap = Map.of(
                    "contents", List.of(partsObj),
                    "generationConfig", genConfig
            );

            String jsonPayload = objectMapper.writeValueAsString(requestBodyMap);

            int requestTimeoutSec = Math.min(25, Math.max(10, timeoutSeconds));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", geminiApiKey != null ? geminiApiKey : "")
                    .timeout(Duration.ofSeconds(requestTimeoutSec))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int statusCode = response.statusCode();
            long retryAfter = parseRetryAfter(response);

            if (statusCode == 200) {
                JsonNode root = objectMapper.readTree(response.body());
                JsonNode candidates = root.path("candidates");
                if (candidates.isArray() && !candidates.isEmpty()) {
                    JsonNode parts = candidates.get(0).path("content").path("parts");
                    if (parts.isArray() && !parts.isEmpty()) {
                        String text = parts.get(0).path("text").asText();
                        return new GeminiHttpResult(true, statusCode, text, null, retryAfter);
                    }
                }
                return new GeminiHttpResult(false, statusCode, null, "Empty candidates in response", retryAfter);
            }

            return new GeminiHttpResult(false, statusCode, null, maskApiKey(response.body()), retryAfter);
        } catch (HttpTimeoutException e) {
            long duration = System.currentTimeMillis() - start;
            return new GeminiHttpResult(false, 408, null, "Request timed out after " + duration + "ms", 0);
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - start;
            boolean isTimeout = isTimeoutException(e);
            int code = isTimeout ? 408 : 500;
            String rawMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            String msg = (isTimeout ? "Request timed out: " : "Request failed: ") + maskApiKey(rawMsg);
            return new GeminiHttpResult(false, code, null, msg, 0);
        }
    }

    public long calculateBackoff(int attempt, long retryAfterSeconds) {
        // Bounded exponential backoff: attempt 1 -> 1500ms, attempt 2 -> 3000ms
        long baseDelayMs = (long) (1500 * Math.pow(2, Math.max(0, attempt - 1)));
        // Add random jitter between 100 and 500ms
        long jitterMs = 100 + (long) (Math.random() * 400);
        long computedDelay = baseDelayMs + jitterMs;

        if (retryAfterSeconds > 0 && retryAfterSeconds <= 15) {
            return Math.max(computedDelay, retryAfterSeconds * 1000L);
        }
        return Math.min(computedDelay, 10000L); // Capped at 10s max
    }

    public boolean isTimeoutException(Throwable t) {
        if (t == null) return false;
        String name = t.getClass().getName();
        String msg = t.getMessage() != null ? t.getMessage().toLowerCase() : "";
        return name.contains("Timeout") || msg.contains("timed out") || msg.contains("timeout") ||
                (t.getCause() != null && isTimeoutException(t.getCause()));
    }

    public long parseRetryAfter(HttpResponse<String> response) {
        if (response == null) return 0;
        Optional<String> header = response.headers().firstValue("Retry-After");
        if (header.isPresent()) {
            try {
                return Long.parseLong(header.get().trim());
            } catch (NumberFormatException ignored) {}
        }
        if (response.body() != null) {
            try {
                JsonNode node = objectMapper.readTree(response.body());
                JsonNode error = node.path("error");
                if (error.has("details")) {
                    for (JsonNode detail : error.path("details")) {
                        if (detail.has("retryDelay")) {
                            String delayStr = detail.path("retryDelay").asText();
                            if (delayStr.endsWith("s")) {
                                delayStr = delayStr.substring(0, delayStr.length() - 1);
                            }
                            return (long) Double.parseDouble(delayStr);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        return 0;
    }

    public String summarizeError(String errorBody) {
        if (errorBody == null || errorBody.isBlank()) return "Unknown error";
        try {
            JsonNode node = objectMapper.readTree(errorBody);
            String message = node.path("error").path("message").asText();
            if (!message.isBlank()) {
                String clean = maskApiKey(message);
                return clean.length() > 150 ? clean.substring(0, 150) + "..." : clean;
            }
        } catch (Exception ignored) {}
        String clean = maskApiKey(errorBody);
        return clean.length() > 150 ? clean.substring(0, 150) + "..." : clean;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private RecommendationSummaryResponse parseAiResponse(
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalEmissions,
            long totalActivities,
            List<TopActivityCategoryResponse> topCategories,
            String responseText) {

        try {
            JsonNode jsonNode = objectMapper.readTree(responseText);

            String summary = jsonNode.path("summary").asText(
                    "Here are your personalized carbon reduction recommendations based on your activity data over the last 30 days."
            );

            BigDecimal rawPotentialReductionKg = BigDecimal.valueOf(
                    jsonNode.path("totalPotentialReductionKg").asDouble(0.0)
            ).setScale(2, RoundingMode.HALF_UP);

            BigDecimal rawPotentialReductionPct = BigDecimal.valueOf(
                    jsonNode.path("totalPotentialReductionPercentage").asDouble(0.0)
            ).setScale(1, RoundingMode.HALF_UP);

            BigDecimal potentialReductionKg = normalizeReductionKg(rawPotentialReductionKg, totalEmissions, "totalPotentialReductionKg");
            BigDecimal potentialReductionPct = normalizeReductionPercentage(rawPotentialReductionPct, potentialReductionKg, totalEmissions);

            List<RecommendationItemResponse> items = new ArrayList<>();
            JsonNode recsNode = jsonNode.path("recommendations");
            if (recsNode.isArray()) {
                for (JsonNode rec : recsNode) {
                    String category = rec.path("category").asText("GENERAL");
                    String activityName = rec.path("activityName").asText(category + " Optimization");
                    BigDecimal currentEmissions = BigDecimal.valueOf(rec.path("currentEmissionsKg").asDouble(0.0)).setScale(2, RoundingMode.HALF_UP);
                    if (currentEmissions.compareTo(BigDecimal.ZERO) < 0) {
                        currentEmissions = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    }
                    String pattern = rec.path("emissionPattern").asText("Frequent emission activity recorded in this category.");
                    String action = rec.path("action").asText("Implement energy and resource efficient practices.");
                    String rationale = rec.path("rationale").asText("Reduces carbon footprint directly based on activity emission factors.");
                    BigDecimal rawEstimatedSavings = BigDecimal.valueOf(rec.path("estimatedPotentialReductionKg").asDouble(0.0)).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal estimatedSavings = normalizeReductionKg(
                            rawEstimatedSavings,
                            currentEmissions.compareTo(BigDecimal.ZERO) > 0 ? currentEmissions : totalEmissions,
                            "estimatedPotentialReductionKg"
                    );

                    String diff = rec.path("difficulty").asText("Medium");
                    if (!List.of("Easy", "Medium", "Hard").contains(diff)) {
                        diff = "Medium";
                    }

                    String impact = rec.path("impact").asText("Medium");
                    if (!List.of("Low", "Medium", "High").contains(impact)) {
                        impact = "Medium";
                    }

                    items.add(new RecommendationItemResponse(
                            category,
                            activityName,
                            currentEmissions,
                            pattern,
                            action,
                            rationale,
                            estimatedSavings,
                            diff,
                            impact
                    ));
                }
            }

            return new RecommendationSummaryResponse(
                    startDate,
                    endDate,
                    totalEmissions,
                    totalActivities,
                    topCategories,
                    items,
                    summary,
                    potentialReductionKg,
                    potentialReductionPct,
                    true,
                    "SUCCESS",
                    OffsetDateTime.now()
            );

        } catch (Exception e) {
            log.error("Failed to parse Gemini recommendations JSON: {}", e.getMessage(), e);
            return new RecommendationSummaryResponse(
                    startDate,
                    endDate,
                    totalEmissions,
                    totalActivities,
                    topCategories,
                    List.of(),
                    "AI recommendations could not be processed. Displaying your actual 30-day activity emission analysis.",
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
                    false,
                    "AI_RESPONSE_PARSE_ERROR",
                    OffsetDateTime.now()
            );
        }
    }

    private BigDecimal normalizeReductionKg(BigDecimal rawReduction, BigDecimal baselineEmissions, String fieldName) {
        if (rawReduction == null || rawReduction.compareTo(BigDecimal.ZERO) <= 0) {
            if (rawReduction != null && rawReduction.compareTo(BigDecimal.ZERO) < 0) {
                log.warn("Received negative {} ({}) from AI response; clamping to 0.00 instead of inverting sign.", fieldName, rawReduction);
            }
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal scaled = rawReduction.setScale(2, RoundingMode.HALF_UP);
        if (baselineEmissions != null && baselineEmissions.compareTo(BigDecimal.ZERO) > 0 && scaled.compareTo(baselineEmissions) > 0) {
            log.warn("Received {} ({}) exceeding baseline emissions ({}); capping at baseline so projected emissions remain >= 0.",
                    fieldName, scaled, baselineEmissions);
            return baselineEmissions.setScale(2, RoundingMode.HALF_UP);
        }
        if (baselineEmissions != null && baselineEmissions.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return scaled;
    }

    private BigDecimal normalizeReductionPercentage(BigDecimal rawPct, BigDecimal normalizedReductionKg, BigDecimal totalEmissions) {
        if (normalizedReductionKg == null || normalizedReductionKg.compareTo(BigDecimal.ZERO) <= 0
                || totalEmissions == null || totalEmissions.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        BigDecimal calculated = normalizedReductionKg
                .multiply(BigDecimal.valueOf(100))
                .divide(totalEmissions, 1, RoundingMode.HALF_UP);
        if (calculated.compareTo(BigDecimal.valueOf(100)) > 0) {
            calculated = BigDecimal.valueOf(100).setScale(1, RoundingMode.HALF_UP);
        }
        if (rawPct == null || rawPct.compareTo(BigDecimal.ZERO) <= 0 || rawPct.compareTo(BigDecimal.valueOf(100)) > 0) {
            return calculated;
        }
        // Keep AI percentage when consistent within 0.5 percentage points; otherwise align with actual ratio
        BigDecimal scaledRaw = rawPct.setScale(1, RoundingMode.HALF_UP);
        if (scaledRaw.subtract(calculated).abs().compareTo(new BigDecimal("0.5")) > 0) {
            return calculated;
        }
        return scaledRaw;
    }

    private void saveRecommendationHistory(User user, String language, RecommendationSummaryResponse response) {
        if (recommendationHistoryRepository == null || user == null || response == null) {
            return;
        }
        try {
            Optional<RecommendationHistory> latest = recommendationHistoryRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId());
            if (latest.isPresent() && latest.get().getCreatedAt() != null) {
                long secondsSinceLast = Math.abs(Duration.between(latest.get().getCreatedAt().toInstant(), Instant.now()).getSeconds());
                if (secondsSinceLast < 5) {
                    log.debug("Skipping duplicate recommendation history save ({}s since last) for user {}", secondsSinceLast, user.getId());
                    return;
                }
            }

            RecommendationHistory hist = new RecommendationHistory();
            hist.setUser(user);
            hist.setLanguage(language);
            hist.setStartDate(response.analysisStartDate() != null ? response.analysisStartDate() : LocalDate.now().minusDays(30));
            hist.setEndDate(response.analysisEndDate() != null ? response.analysisEndDate() : LocalDate.now());
            hist.setTotalEmissionsKg(response.totalEmissionsKg() != null ? response.totalEmissionsKg() : BigDecimal.ZERO);
            hist.setTotalActivitiesLogged(response.totalActivitiesLogged());
            hist.setTotalPotentialReductionKg(response.totalPotentialReductionKg() != null ? response.totalPotentialReductionKg() : BigDecimal.ZERO);
            hist.setTotalPotentialReductionPercentage(response.totalPotentialReductionPercentage() != null ? response.totalPotentialReductionPercentage() : BigDecimal.ZERO);
            hist.setAiSummary(response.aiSummary());
            hist.setRecommendationsCount(response.recommendations() != null ? response.recommendations().size() : 0);
            hist.setPayloadJson(objectMapper.writeValueAsString(response));

            recommendationHistoryRepository.save(hist);
            log.info("Saved recommendation history for user {} in language {}", user.getId(), language);
        } catch (Exception e) {
            log.error("Failed to persist recommendation history for user {}: {}", user.getId(), e.getMessage());
        }
    }

    public RecommendationOverviewResponse getOverviewOnly(String email, String lang) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Long userId = user.getId();
        String normalizedLang = normalizeLanguage(lang);

        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(30);

        List<ActivityLog> logs = activityRepository
                .findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, startDate, endDate);

        BigDecimal totalEmissions = logs.stream()
                .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        long totalActivities = logs.size();

        Map<String, List<ActivityLog>> byCategory = logs.stream()
                .collect(Collectors.groupingBy(l -> l.getCategory() != null ? l.getCategory().trim().toUpperCase() : "OTHER"));

        String highestCategory = "GENERAL";
        BigDecimal highestCategoryEmissions = BigDecimal.ZERO;
        BigDecimal highestCategoryPercentage = BigDecimal.ZERO;

        for (Map.Entry<String, List<ActivityLog>> entry : byCategory.entrySet()) {
            BigDecimal catTotal = entry.getValue().stream()
                    .map(l -> l.getCo2eKg() != null ? l.getCo2eKg() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);

            if (catTotal.compareTo(highestCategoryEmissions) > 0) {
                highestCategoryEmissions = catTotal;
                highestCategory = entry.getKey();
            }
        }

        if (totalEmissions.compareTo(BigDecimal.ZERO) > 0) {
            highestCategoryPercentage = highestCategoryEmissions
                    .multiply(BigDecimal.valueOf(100))
                    .divide(totalEmissions, 1, RoundingMode.HALF_UP);
        }

        CacheKey cacheKey = new CacheKey(userId, normalizedLang);
        CachedRecommendation cached = recommendationCache.get(cacheKey);

        RecommendationSummaryResponse latestRec = null;
        OffsetDateTime lastGeneratedAt = null;

        if (cached != null && cached.response() != null && cached.response().aiAvailable()) {
            latestRec = cached.response();
            lastGeneratedAt = cached.response().generatedAt();
        } else if (recommendationHistoryRepository != null) {
            Optional<RecommendationHistory> dbHistory = recommendationHistoryRepository
                    .findFirstByUserIdAndLanguageOrderByCreatedAtDesc(userId, normalizedLang)
                    .or(() -> recommendationHistoryRepository.findFirstByUserIdOrderByCreatedAtDesc(userId));

            if (dbHistory.isPresent()) {
                RecommendationHistory hist = dbHistory.get();
                lastGeneratedAt = hist.getCreatedAt();
                try {
                    latestRec = objectMapper.readValue(hist.getPayloadJson(), RecommendationSummaryResponse.class);
                    if (latestRec != null && latestRec.aiAvailable()) {
                        recommendationCache.put(cacheKey, new CachedRecommendation(latestRec, Instant.now()));
                    }
                } catch (Exception e) {
                    log.warn("Could not deserialize saved recommendation payload for user {}: {}", userId, e.getMessage());
                }
            }
        }

        BigDecimal rawPotentialReductionKg = latestRec != null ? latestRec.totalPotentialReductionKg() : BigDecimal.ZERO;
        BigDecimal rawPotentialReductionPct = latestRec != null ? latestRec.totalPotentialReductionPercentage() : BigDecimal.ZERO;
        BigDecimal potentialReductionKg = normalizeReductionKg(rawPotentialReductionKg, totalEmissions, "overview.potentialMonthlyReductionKg");
        BigDecimal potentialReductionPct = normalizeReductionPercentage(rawPotentialReductionPct, potentialReductionKg, totalEmissions);

        return new RecommendationOverviewResponse(
                totalEmissions,
                highestCategory,
                highestCategoryEmissions,
                highestCategoryPercentage,
                totalActivities,
                potentialReductionKg,
                potentialReductionPct,
                lastGeneratedAt,
                latestRec,
                totalActivities > 0,
                latestRec != null && !latestRec.recommendations().isEmpty()
        );
    }

    public List<RecommendationHistorySummaryResponse> getUserHistory(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (recommendationHistoryRepository == null) {
            return List.of();
        }

        return recommendationHistoryRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(h -> new RecommendationHistorySummaryResponse(
                        h.getId(),
                        h.getStartDate(),
                        h.getEndDate(),
                        h.getTotalEmissionsKg(),
                        h.getTotalActivitiesLogged(),
                        h.getTotalPotentialReductionKg(),
                        h.getTotalPotentialReductionPercentage(),
                        h.getRecommendationsCount(),
                        h.getAiSummary(),
                        h.getLanguage(),
                        h.getCreatedAt()
                ))
                .toList();
    }

    public RecommendationSummaryResponse getHistoryDetail(String email, Long historyId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (recommendationHistoryRepository == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation history not available");
        }

        RecommendationHistory history = recommendationHistoryRepository.findByIdAndUserId(historyId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation history record not found"));

        try {
            return objectMapper.readValue(history.getPayloadJson(), RecommendationSummaryResponse.class);
        } catch (Exception e) {
            log.error("Failed to parse historical recommendation payload: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to load historical recommendation details");
        }
    }
}
