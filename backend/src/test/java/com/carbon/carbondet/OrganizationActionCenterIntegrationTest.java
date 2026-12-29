package com.carbon.carbondet;

import com.carbon.carbondet.dto.OrganizationActionCenterResponse;
import com.carbon.carbondet.dto.OrganizationTargetUpdateRequest;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.OrganizationActionCenterService;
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
class OrganizationActionCenterIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private OrganizationActionCenterService actionCenterService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Organization createOrg(String suffix) {
        Organization org = new Organization();
        org.setOrganizationName("EcoCorp " + suffix);
        org.setEmail("org-" + suffix + "@example.com");
        org.setPasswordHash(passwordEncoder.encode("Password123"));
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        return organizationRepository.save(org);
    }

    private User createEmployee(Organization org, String suffix, String name) {
        User u = new User();
        u.setName(name);
        u.setEmail("emp-" + suffix + "@example.com");
        u.setPasswordHash(passwordEncoder.encode("Password123"));
        u.setRole(Role.USER);
        u.setActive(true);
        u = userRepository.save(u);

        OrganizationEmployee link = new OrganizationEmployee();
        link.setOrganization(org);
        link.setUser(u);
        organizationEmployeeRepository.save(link);
        return u;
    }

    private void addActivity(User user, String category, BigDecimal co2eKg, LocalDate date) {
        ActivityLog log = new ActivityLog();
        log.setUser(user);
        log.setCategory(category);
        log.setActivityType("petrol_car");
        log.setQuantity(BigDecimal.ONE);
        log.setUnit("units");
        log.setEmissionFactorSnapshot(co2eKg);
        log.setCo2eKg(co2eKg);
        log.setLogDate(date);
        activityLogRepository.save(log);
    }

    @Test
    void actionCenter_calculatesParticipationTargetAlertsActionsAndIsolatesOrgs() {
        String s1 = UUID.randomUUID().toString().substring(0, 8);
        String s2 = UUID.randomUUID().toString().substring(0, 8);

        Organization orgA = createOrg(s1);
        Organization orgB = createOrg(s2);

        // Newly registered org B has no employees & no target
        OrganizationActionCenterResponse emptyB =
                actionCenterService.getActionCenter(orgB.getEmail(), "MONTHLY", null, null);
        assertThat(emptyB.participation().totalEmployees()).isZero();
        assertThat(emptyB.target().configured()).isFalse();
        assertThat(emptyB.target().status()).isEqualTo("NOT_CONFIGURED");
        assertThat(emptyB.recommendedActions())
                .extracting(OrganizationActionCenterResponse.RecommendedAction::code)
                .contains("ADD_EMPLOYEES", "SET_MONTHLY_TARGET");

        // Org A has 3 employees; only 1 logs in the current 30-day window -> 33.3% participation
        User emp1 = createEmployee(orgA, s1 + "a", "Aarav");
        createEmployee(orgA, s1 + "b", "Meera");
        createEmployee(orgA, s1 + "c", "Kabir");

        // Org B employee logs huge emission to verify strict cross-org isolation
        User orgBEmp = createEmployee(orgB, s2 + "x", "OtherOrgUser");
        addActivity(orgBEmp, "ENERGY", new BigDecimal("5000.00"), LocalDate.now().minusDays(1));

        // Org A: prior 30-day baseline = 50 kg, current 30-day = 120 kg (+140% spike)
        addActivity(emp1, "TRANSPORTATION", new BigDecimal("50.00"), LocalDate.now().minusDays(35));
        addActivity(emp1, "TRANSPORTATION", new BigDecimal("120.00"), LocalDate.now().minusDays(2));

        // Initially unconfigured target
        OrganizationActionCenterResponse initialA =
                actionCenterService.getActionCenter(orgA.getEmail(), "MONTHLY", null, null);
        assertThat(initialA.participation().totalEmployees()).isEqualTo(3);
        assertThat(initialA.participation().loggedCount()).isEqualTo(1);
        assertThat(initialA.participation().notLoggedCount()).isEqualTo(2);
        assertThat(initialA.participation().participationPercent()).isEqualTo(33.3);
        assertThat(initialA.target().configured()).isFalse();
        assertThat(initialA.target().currentEmissionsKg()).isEqualByComparingTo("120.00");
        assertThat(initialA.topCategory().category()).isEqualTo("TRANSPORTATION");
        assertThat(initialA.alerts())
                .extracting(OrganizationActionCenterResponse.ActionAlert::code)
                .contains("EMISSION_SPIKE", "HIGH_EMITTER_EMPLOYEE", "LOW_PARTICIPATION");
        assertThat(initialA.recommendedActions())
                .extracting(OrganizationActionCenterResponse.RecommendedAction::code)
                .contains("REDUCE_TRANSPORT", "IMPROVE_PARTICIPATION");

        // Org B must remain completely isolated (not affected by Org A)
        OrganizationActionCenterResponse checkB =
                actionCenterService.getActionCenter(orgB.getEmail(), "MONTHLY", null, null);
        assertThat(checkB.participation().totalEmployees()).isEqualTo(1);
        assertThat(checkB.target().currentEmissionsKg()).isEqualByComparingTo("5000.00");

        // Target ON_TRACK (200 kg -> 60% used)
        OrganizationActionCenterResponse onTrack = actionCenterService.updateMonthlyTarget(
                orgA.getEmail(), new OrganizationTargetUpdateRequest(new BigDecimal("200.00")));
        assertThat(onTrack.target().configured()).isTrue();
        assertThat(onTrack.target().status()).isEqualTo("ON_TRACK");
        assertThat(onTrack.target().remainingBudgetKg()).isEqualByComparingTo("80.00");
        assertThat(onTrack.target().usedPercent()).isEqualTo(60.0);

        // Target AT_RISK (140 kg -> 85.7% used)
        OrganizationActionCenterResponse atRisk = actionCenterService.updateMonthlyTarget(
                orgA.getEmail(), new OrganizationTargetUpdateRequest(new BigDecimal("140.00")));
        assertThat(atRisk.target().status()).isEqualTo("AT_RISK");
        assertThat(atRisk.target().remainingBudgetKg()).isEqualByComparingTo("20.00");
        assertThat(atRisk.alerts())
                .extracting(OrganizationActionCenterResponse.ActionAlert::code)
                .contains("TARGET_AT_RISK");

        // Target EXCEEDED (100 kg -> 120% used, 20 kg exceeded)
        OrganizationActionCenterResponse exceeded = actionCenterService.updateMonthlyTarget(
                orgA.getEmail(), new OrganizationTargetUpdateRequest(new BigDecimal("100.00")));
        assertThat(exceeded.target().status()).isEqualTo("TARGET_EXCEEDED");
        assertThat(exceeded.target().exceededByKg()).isEqualByComparingTo("20.00");
        assertThat(exceeded.target().remainingBudgetKg()).isEqualByComparingTo("0.00");
        assertThat(exceeded.alerts())
                .extracting(OrganizationActionCenterResponse.ActionAlert::code)
                .contains("TARGET_EXCEEDED");

        // Clearing target resets cleanly to NOT_CONFIGURED
        OrganizationActionCenterResponse cleared = actionCenterService.updateMonthlyTarget(
                orgA.getEmail(), new OrganizationTargetUpdateRequest(null));
        assertThat(cleared.target().configured()).isFalse();
        assertThat(cleared.target().status()).isEqualTo("NOT_CONFIGURED");
    }
}
