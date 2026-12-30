package com.carbon.carbondet.security.oauth2;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class CookieUtils {

    private static final Logger log = LoggerFactory.getLogger(CookieUtils.class);

    private CookieUtils() {}

    public static Optional<Cookie> getCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null && cookies.length > 0) {
            for (Cookie cookie : cookies) {
                if (cookie.getName().equals(name)) {
                    return Optional.of(cookie);
                }
            }
        }
        return Optional.empty();
    }

    public static void addCookie(HttpServletResponse response, String name, String value, int maxAge) {
        addCookie(null, response, name, value, maxAge);
    }

    public static void addCookie(HttpServletRequest request, HttpServletResponse response, String name, String value, int maxAge) {
        Cookie cookie = new Cookie(name, value);
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(maxAge);
        if (isSecureRequest(request)) {
            cookie.setSecure(true);
        }
        try {
            cookie.setAttribute("SameSite", "Lax");
        } catch (NoSuchMethodError | Exception ignored) {
            // Fallback for servlet environments where setAttribute is not present
        }
        response.addCookie(cookie);
    }

    public static void deleteCookie(HttpServletRequest request, HttpServletResponse response, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null && cookies.length > 0) {
            for (Cookie cookie : cookies) {
                if (cookie.getName().equals(name)) {
                    cookie.setValue("");
                    cookie.setPath("/");
                    cookie.setHttpOnly(true);
                    cookie.setMaxAge(0);
                    if (isSecureRequest(request)) {
                        cookie.setSecure(true);
                    }
                    try {
                        cookie.setAttribute("SameSite", "Lax");
                    } catch (NoSuchMethodError | Exception ignored) {
                        // Fallback for servlet environments where setAttribute is not present
                    }
                    response.addCookie(cookie);
                }
            }
        }
    }

    private static boolean isSecureRequest(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        if (request.isSecure()) {
            return true;
        }
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        return forwardedProto != null && forwardedProto.split(",")[0].trim().equalsIgnoreCase("https");
    }

    public static String serialize(Object object) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
             ObjectOutputStream objectOutputStream = new ObjectOutputStream(byteArrayOutputStream)) {
            objectOutputStream.writeObject(object);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(byteArrayOutputStream.toByteArray());
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to serialize object for cookie", e);
        }
    }

    private static final Set<String> ALLOWED_DESERIALIZATION_CLASSES = Set.of(
            "org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest",
            "org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponseType",
            "org.springframework.security.oauth2.core.AuthorizationGrantType",
            "java.util.HashMap",
            "java.util.LinkedHashMap",
            "java.util.HashSet",
            "java.util.LinkedHashSet",
            "java.util.Collections$UnmodifiableMap",
            "java.util.Collections$UnmodifiableSet",
            "java.util.Collections$UnmodifiableCollection",
            "java.util.Collections$EmptyMap",
            "java.util.Collections$EmptySet",
            "java.lang.String",
            "java.lang.Object",
            "java.lang.Enum"
    );

    private static final ObjectInputFilter OAUTH2_COOKIE_FILTER = info -> {
        if (info.depth() > 8 || info.references() > 150 || info.arrayLength() > 100) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> clazz = info.serialClass();
        if (clazz == null) {
            return ObjectInputFilter.Status.UNDECIDED;
        }
        if (clazz.isArray()) {
            Class<?> componentType = clazz.getComponentType();
            return componentType == String.class || componentType == Map.Entry.class
                    ? ObjectInputFilter.Status.ALLOWED
                    : ObjectInputFilter.Status.REJECTED;
        }
        return ALLOWED_DESERIALIZATION_CLASSES.contains(clazz.getName())
                ? ObjectInputFilter.Status.ALLOWED
                : ObjectInputFilter.Status.REJECTED;
    };

    public static <T> T deserialize(Cookie cookie, Class<T> cls) {
        if (cookie == null || cookie.getValue() == null || cookie.getValue().isBlank()) {
            return null;
        }
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(cookie.getValue());
            try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(bytes);
                 ObjectInputStream objectInputStream = new ObjectInputStream(byteArrayInputStream)) {
                objectInputStream.setObjectInputFilter(OAUTH2_COOKIE_FILTER);
                Object obj = objectInputStream.readObject();
                return cls.isInstance(obj) ? cls.cast(obj) : null;
            }
        } catch (Exception e) {
            log.warn("Failed to deserialize cookie '{}': {}", cookie.getName(), e.getClass().getSimpleName());
            return null;
        }
    }
}
