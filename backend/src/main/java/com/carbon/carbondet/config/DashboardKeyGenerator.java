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

@Component("dashboardKeyGenerator")
public class DashboardKeyGenerator implements KeyGenerator {

    private final UserRepository userRepository;
    private final Cache<String, Long> userEmailToIdCache;

    public DashboardKeyGenerator(UserRepository userRepository) {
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
        return userId.toString();
    }
}
