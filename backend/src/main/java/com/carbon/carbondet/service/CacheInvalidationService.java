package com.carbon.carbondet.service;

import com.carbon.carbondet.config.AnalyticsKeyGenerator;
import com.carbon.carbondet.config.DashboardKeyGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentMap;

@Service
public class CacheInvalidationService {

    private static final Logger log = LoggerFactory.getLogger(CacheInvalidationService.class);

    private final CacheManager cacheManager;
    private final RedisTemplate<String, Object> redisTemplate;

    @Autowired(required = false)
    private AnalyticsKeyGenerator analyticsKeyGenerator;

    @Autowired(required = false)
    private DashboardKeyGenerator dashboardKeyGenerator;

    @Autowired(required = false)
    private RecommendationService recommendationService;

    public CacheInvalidationService(
            @Autowired(required = false) CacheManager cacheManager,
            @Autowired(required = false) RedisTemplate<String, Object> redisTemplate) {
        this.cacheManager = cacheManager;
        this.redisTemplate = redisTemplate;
    }

    public void evictEmailMapping(String email) {
        if (email != null) {
            if (analyticsKeyGenerator != null) {
                analyticsKeyGenerator.evictEmail(email);
            }
            if (dashboardKeyGenerator != null) {
                dashboardKeyGenerator.evictEmail(email);
            }
        }
    }

    public void evictUserCaches(Long userId) {
        if (userId == null) {
            return;
        }

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    performEviction(userId);
                }
            });
        } else {
            performEviction(userId);
        }
    }

    public void performEviction(Long userId) {
        log.debug("Evicting analytics and dashboard caches for user ID: {}", userId);

        if (recommendationService != null) {
            recommendationService.evictUserCache(userId);
        }

        // 1. Evict dashboard cache for this user
        if (cacheManager != null) {
            Cache dashboardCache = cacheManager.getCache("dashboard");
            if (dashboardCache != null) {
                dashboardCache.evict(userId.toString());
                dashboardCache.evict(userId);
            }
        }

        // 2. Evict analytics cache entries for this user via non-blocking Redis SCAN
        if (redisTemplate != null) {
            try {
                redisTemplate.delete("dashboard::" + userId);
                String pattern = "analytics::" + userId + ":*";
                ScanOptions scanOptions = ScanOptions.scanOptions()
                        .match(pattern)
                        .count(100)
                        .build();

                int totalDeleted = 0;
                List<String> batch = new ArrayList<>(100);

                try (Cursor<String> cursor = redisTemplate.scan(scanOptions)) {
                    while (cursor.hasNext()) {
                        batch.add(cursor.next());
                        if (batch.size() >= 100) {
                            Long deleted = redisTemplate.delete(batch);
                            totalDeleted += (deleted != null ? deleted.intValue() : batch.size());
                            batch.clear();
                        }
                    }
                    if (!batch.isEmpty()) {
                        Long deleted = redisTemplate.delete(batch);
                        totalDeleted += (deleted != null ? deleted.intValue() : batch.size());
                    }
                }
                log.debug("Evicted {} Redis analytics cache keys via SCAN for user ID: {}", totalDeleted, userId);
            } catch (Exception e) {
                log.warn("Direct Redis key eviction failed for user ID {}: {}", userId, e.getMessage());
            }
        }

        // 3. Fallback for in-memory ConcurrentMapCache (used in specific test profiles)
        if (cacheManager != null) {
            Cache analyticsCache = cacheManager.getCache("analytics");
            if (analyticsCache != null && analyticsCache.getNativeCache() instanceof ConcurrentMap<?, ?> map) {
                String prefix = userId + ":";
                map.keySet().removeIf(key -> key != null && key.toString().startsWith(prefix));
            }
        }

        // 4. Evict leaderboard cache so community rankings and peer benchmarks stay up-to-date
        evictLeaderboardCache();
    }

    public void evictLeaderboardCache() {
        if (cacheManager != null) {
            Cache leaderboardCache = cacheManager.getCache("leaderboard");
            if (leaderboardCache != null) {
                leaderboardCache.clear();
            }
        }
        if (redisTemplate != null) {
            try {
                String pattern = "leaderboard::*";
                ScanOptions scanOptions = ScanOptions.scanOptions().match(pattern).count(100).build();
                List<String> batch = new ArrayList<>();
                try (Cursor<String> cursor = redisTemplate.scan(scanOptions)) {
                    while (cursor.hasNext()) {
                        batch.add(cursor.next());
                        if (batch.size() >= 100) {
                            redisTemplate.delete(batch);
                            batch.clear();
                        }
                    }
                    if (!batch.isEmpty()) {
                        redisTemplate.delete(batch);
                    }
                }
            } catch (Exception e) {
                log.warn("Leaderboard cache eviction failed: {}", e.getMessage());
            }
        }
    }
}
