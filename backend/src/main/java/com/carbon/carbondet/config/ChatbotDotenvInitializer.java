package com.carbon.carbondet.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads local .env / backend/.env entries into Spring's Environment at lowest precedence
 * so dedicated environment secrets (e.g., CARBON_CHATBOT_GEMINI_API_KEY) work reliably
 * in local development without interfering with OS env vars or test property overrides.
 */
public class ChatbotDotenvInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String PROPERTY_SOURCE_NAME = "localDotenvProperties";

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        ConfigurableEnvironment env = applicationContext.getEnvironment();
        if (env.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }

        Map<String, Object> loaded = new LinkedHashMap<>();
        for (Path candidate : List.of(Paths.get(".env"), Paths.get("backend", ".env"))) {
            if (Files.isRegularFile(candidate)) {
                parseDotenvFile(candidate, loaded);
            }
        }

        if (!loaded.isEmpty()) {
            env.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, loaded));
        }
    }

    private void parseDotenvFile(Path path, Map<String, Object> target) {
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String rawLine : lines) {
                if (rawLine == null) continue;
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("export ")) {
                    line = line.substring(7).trim();
                }
                int sep = line.indexOf('=');
                if (sep <= 0) continue;

                String key = line.substring(0, sep).trim();
                String val = line.substring(sep + 1).trim();
                if ((val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2)
                        || (val.startsWith("'") && val.endsWith("'") && val.length() >= 2)) {
                    val = val.substring(1, val.length() - 1);
                }
                if (!key.isEmpty()) {
                    target.putIfAbsent(key, val);
                }
            }
        } catch (IOException ignored) {
            // Best-effort loading for local development .env
        }
    }
}
