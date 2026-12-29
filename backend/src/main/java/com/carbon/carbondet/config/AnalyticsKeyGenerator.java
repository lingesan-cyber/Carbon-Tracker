package com.carbon.carbondet.config;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.UserRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.Duration;
import java.time.LocalDate;

@Component("analyticsKeyGenerator")
public class AnalyticsKeyGenerator implements KeyGenerator {

    private final UserRepository userRepository;
    private final Cache<String, Long> userEmailToIdCache;

    public AnalyticsKeyGenerator(UserRepository userRepository) {
        this.userRepository = userRepository;
        this.userEmailToIdCache = Caffeine.newBuilder()
                .maximumSize(5_000)
                .expireAfterWrite(Duration.ofMinutes(15))
                .build();
    }

    public void evictEmail(String email) {
        if (email != null) {
            userEmailToIdCache.invalidate(email);
        }
    }

    public Long resolveUserId(String email) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && email.equalsIgnoreCase(auth.getName()) && auth.getDetails() instanceof Long uid && uid > 0L) {
            return uid;
        }

        Long cached = userEmailToIdCache.getIfPresent(email);
        if (cached != null && cached > 0L) {
            return cached;
        }

        Long resolved = userRepository.findByEmail(email).map(User::getId).orElse(0L);
        if (resolved > 0L) {
            userEmailToIdCache.put(email, resolved);
        }
        return resolved;
    }

    @Override
    public Object generate(Object target, Method method, Object... params) {
        if (params == null || params.length == 0 || !(params[0] instanceof String email)) {
            return "default";
        }

        Long userId = resolveUserId(email);

        LocalDate requestedFrom = (params.length > 1 && params[1] instanceof LocalDate f) ? f : null;
        LocalDate requestedTo = (params.length > 2 && params[2] instanceof LocalDate t) ? t : null;

        LocalDate to = requestedTo == null ? LocalDate.now() : requestedTo;
        LocalDate from = requestedFrom == null ? to.minusMonths(5).withDayOfMonth(1) : requestedFrom;

        return userId + ":" + from + ":" + to;
    }
}
