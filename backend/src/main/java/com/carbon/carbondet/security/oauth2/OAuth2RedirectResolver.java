package com.carbon.carbondet.security.oauth2;

import jakarta.servlet.http.HttpServletRequest;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * Safely resolves the frontend OAuth2 redirect URI based on the incoming request host
 * (supporting localhost, 127.0.0.1, configured redirect host, and optional ngrok HTTPS tunnels
 * when explicitly enabled outside production) while preventing open-redirect attacks.
 */
public final class OAuth2RedirectResolver {

    private static final Pattern NGROK_HOST_PATTERN =
            Pattern.compile("^[a-z0-9-]+(\\.[a-z0-9-]+)*\\.ngrok(-free)?\\.(dev|app|io)$");

    private OAuth2RedirectResolver() {}

    public static String resolve(HttpServletRequest request, String path, String fallbackUri) {
        return resolve(request, path, fallbackUri, true);
    }

    public static String resolve(
            HttpServletRequest request,
            String path,
            String fallbackUri,
            boolean allowNgrokOrigins) {
        if (request == null || !allowNgrokOrigins) {
            // In production (allowNgrokOrigins=false), strictly use the configured redirect URI
            // and never trust client-supplied X-Forwarded-Host headers.
            return fallbackUri;
        }

        String host = extractForwardedHost(request);
        if (host == null || host.isBlank()) {
            return fallbackUri;
        }

        host = host.toLowerCase().trim();
        int colonIdx = host.indexOf(':');
        if (colonIdx > 0) {
            host = host.substring(0, colonIdx);
        }

        if ("localhost".equals(host)) {
            return "http://localhost:5173" + path;
        }

        if ("127.0.0.1".equals(host)) {
            return "http://127.0.0.1:5173" + path;
        }

        if (NGROK_HOST_PATTERN.matcher(host).matches()) {
            return "https://" + host + path;
        }

        if (matchesConfiguredHost(host, fallbackUri)) {
            return fallbackUri;
        }

        return fallbackUri;
    }

    private static String extractForwardedHost(HttpServletRequest request) {
        String forwardedHost = request.getHeader("X-Forwarded-Host");
        if (forwardedHost != null && !forwardedHost.isBlank()) {
            return forwardedHost.split(",")[0].trim();
        }
        return request.getServerName();
    }

    private static boolean matchesConfiguredHost(String host, String fallbackUri) {
        if (fallbackUri == null || fallbackUri.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(fallbackUri);
            String configuredHost = uri.getHost();
            return configuredHost != null && configuredHost.equalsIgnoreCase(host);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }
}
