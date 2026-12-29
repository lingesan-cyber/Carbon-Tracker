package com.carbon.carbondet;

import com.carbon.carbondet.dto.PlatformHealthResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.SupportTicketRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.AdminPlatformHealthService;
import com.carbon.carbondet.service.AdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(properties = "carbon.routines.run-on-startup=false")
class AdminPlatformHealthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AdminPlatformHealthService healthService;

    @Autowired
    private AdminService adminService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private SupportTicketRepository supportTicketRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void getPlatformHealth_detectsRealIssuesFromDatabaseAndPreservesAdminOverview() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setName("Health User " + suffix);
        user.setEmail("health-user-" + suffix + "@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123"));
        user.setRole(Role.USER);
        user.setActive(true);
        user = userRepository.save(user);

        // Insert 2 identical activities with NULL emission factor (triggers missing factor CRITICAL + duplicate WARNING)
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 2; i++) {
            ActivityLog a = new ActivityLog();
            a.setUser(user);
            a.setEmissionFactor(null);
            a.setCategory("TRANSPORTATION");
            a.setActivityType("petrol_car");
            a.setQuantity(new BigDecimal("10"));
            a.setUnit("km");
            a.setLogDate(today);
            a.setEmissionFactorSnapshot(new BigDecimal("0.192"));
            a.setCo2eKg(new BigDecimal("1.92"));
            activityLogRepository.save(a);
        }

        // Insert a HIGH priority OPEN support ticket
        SupportTicket ticket = new SupportTicket();
        ticket.setTicketNumber("TKT-" + suffix.toUpperCase());
        ticket.setUser(user);
        ticket.setSubject("Urgent data issue");
        ticket.setCategory(TicketCategory.TECHNICAL_ISSUE);
        ticket.setPriority(TicketPriority.HIGH);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setDescription("Testing real platform health alert detection.");
        supportTicketRepository.save(ticket);

        PlatformHealthResponse health = healthService.getPlatformHealth();

        assertThat(health.overallStatus()).isEqualTo("CRITICAL");
        assertThat(health.checks()).hasSize(6);

        PlatformHealthResponse.HealthCheckItem factorCheck = health.checks().stream()
                .filter(c -> "emission-factor-coverage".equals(c.key()))
                .findFirst().orElseThrow();
        assertThat(factorCheck.status()).isEqualTo("CRITICAL");
        assertThat(factorCheck.affectedCount()).isGreaterThanOrEqualTo(2);

        PlatformHealthResponse.HealthCheckItem integrityCheck = health.checks().stream()
                .filter(c -> "data-integrity".equals(c.key()))
                .findFirst().orElseThrow();
        assertThat(integrityCheck.affectedCount()).isGreaterThanOrEqualTo(1);

        assertThat(health.priorityAlerts())
                .anyMatch(a -> "missing-emission-factors".equals(a.id()) && "CRITICAL".equals(a.severity()))
                .anyMatch(a -> "high-priority-tickets".equals(a.id()) && "/admin/support".equals(a.actionUrl()));

        assertThat(health.services())
                .anyMatch(s -> "database".equals(s.key()) && "UP".equals(s.status()));

        // Existing /api/admin/overview remains intact with emissionsByCategory and mostActiveUsers
        assertThat(adminService.overview(null, null))
                .containsKeys("emissionsByCategory", "mostActiveUsers", "emissionTrend", "totalEmissions");
    }
}
