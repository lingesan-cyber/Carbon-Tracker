package com.carbon.carbondet;

import com.github.fppt.jedismock.RedisServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

public abstract class AbstractIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(AbstractIntegrationTest.class);

    protected static final PostgreSQLContainer<?> postgres;
    protected static final RedisServer redisServer;

    static {
        // Start isolated PostgreSQL Testcontainer
        postgres = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("test_carbon_tracker")
                .withUsername("test_user")
                .withPassword("test_password");
        postgres.start();
        log.info("Started isolated PostgreSQL Testcontainer at {}", postgres.getJdbcUrl());

        // Start isolated embedded Redis mock server
        try {
            redisServer = RedisServer.newRedisServer().start();
            log.info("Started isolated embedded Redis mock server on port {}", redisServer.getBindPort());
        } catch (IOException e) {
            throw new RuntimeException("Failed to start embedded Redis mock server", e);
        }
    }

    @DynamicPropertySource
    static void configureDynamicProperties(DynamicPropertyRegistry registry) {
        // Dynamic PostgreSQL Testcontainer properties
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");

        // Flyway & Hibernate validation on test database
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");

        // Dynamic Redis properties
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> redisServer.getBindPort());
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.data.redis.timeout", () -> "2000ms");
    }

    @BeforeAll
    static void verifyTestIsolation() {
        if (!postgres.isRunning()) {
            throw new IllegalStateException("CRITICAL SAFETY CHECK: PostgreSQL Testcontainer is NOT running! Aborting tests.");
        }
        String testJdbcUrl = postgres.getJdbcUrl();
        if (testJdbcUrl.contains(":5432/carbon_tracker") || testJdbcUrl.contains("localhost:5432")) {
            throw new IllegalStateException("CRITICAL SAFETY ABORT: Test datasource points to development database! Aborting immediately.");
        }
    }

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifyDatabaseConnectionIsIsolated() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            if (url.contains(":5432/carbon_tracker") || (url.contains("localhost:5432") && !url.contains(String.valueOf(postgres.getFirstMappedPort())))) {
                throw new IllegalStateException("CRITICAL SAFETY ABORT: Connection is connected to localhost:5432/carbon_tracker! Tests aborted.");
            }
        }
    }

    @AfterAll
    static void stopServers() throws IOException {
        // Reusable across test classes during the JVM lifecycle; JVM shutdown hook handles cleanup
    }
}
