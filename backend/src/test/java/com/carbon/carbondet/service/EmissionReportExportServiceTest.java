package com.carbon.carbondet.service;

import com.carbon.carbondet.controller.AdminController;
import com.carbon.carbondet.controller.AdminOrganizationController;
import com.carbon.carbondet.controller.AnalyticsController;
import com.carbon.carbondet.controller.OrganizationController;
import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.dto.EmissionReportData.ExportFile;
import com.carbon.carbondet.entity.*;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.*;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmissionReportExportServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ActivityLogRepository activityRepository;
    @Mock
    private GoalRepository goalRepository;
    @Mock
    private UserBadgeRepository userBadgeRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private OrganizationEmployeeRepository employeeRepository;
    @Mock
    private OrganizationAuthService organizationAuthService;
    @Mock
    private OrganizationAnalyticsService organizationAnalyticsService;

    private EmissionReportExcelBuilder excelBuilder;
    private EmissionReportExportService exportService;

    private User alice;
    private User bob;
    private Organization acme;
    private OrganizationEmployee aliceEmp;

    @BeforeEach
    void setUp() {
        excelBuilder = new EmissionReportExcelBuilder();
        exportService = new EmissionReportExportService(
                userRepository,
                activityRepository,
                goalRepository,
                userBadgeRepository,
                organizationRepository,
                employeeRepository,
                organizationAuthService,
                organizationAnalyticsService,
                excelBuilder
        );

        alice = new User();
        alice.setId(10L);
        alice.setName("Alice Green");
        alice.setEmail("alice@example.com");
        alice.setRole(Role.USER);
        alice.setActive(true);
        alice.setCity("Bengaluru");
        alice.setCountry("India");

        bob = new User();
        bob.setId(20L);
        bob.setName("Bob Outside");
        bob.setEmail("bob@other.com");
        bob.setRole(Role.USER);
        bob.setActive(true);

        acme = new Organization();
        acme.setId(100L);
        acme.setOrganizationName("Acme Eco Corp");
        acme.setEmail("org@acme.com");
        acme.setIndustry("Technology");
        acme.setStatus(OrganizationStatus.ACTIVE);
        acme.setContactEmail("contact@acme.com");
        acme.setContactPhone("+91-9876543210");
        acme.setCity("Mumbai");
        acme.setCountry("India");

        aliceEmp = new OrganizationEmployee();
        aliceEmp.setId(1L);
        aliceEmp.setOrganization(acme);
        aliceEmp.setUser(alice);
        aliceEmp.setDepartment("Engineering");
        aliceEmp.setEmployeeCode("EMP-001");
    }

    @Test
    void personalReportGeneratesValidMultiSheetWorkbookWithGoalsBadgesAndCharts() throws Exception {
        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);

        ActivityLog a1 = activity(1L, alice, "TRANSPORTATION", "petrol_car", "100", "km", "0.1920", "19.2000", LocalDate.of(2026, 10, 12));
        ActivityLog a2 = activity(2L, alice, "ENERGY", "grid_electricity", "50", "kWh", "0.3850", "19.2500", LocalDate.of(2026, 11, 5));

        Goal goal = new Goal();
        goal.setId(1L);
        goal.setUser(alice);
        goal.setTitle("Cut Commute Emissions");
        goal.setCategory("TRANSPORTATION");
        goal.setStatus(GoalStatus.ACTIVE);
        goal.setPredictionStatus("ON_TRACK");
        goal.setStartDate(LocalDate.of(2026, 10, 1));
        goal.setEndDate(LocalDate.of(2026, 12, 31));
        goal.setBaselineEmissions(new BigDecimal("100.00"));
        goal.setTargetReductionPercentage(new BigDecimal("20.0"));
        goal.setTargetEmissions(new BigDecimal("80.00"));
        goal.setCurrentEmissions(new BigDecimal("85.00"));
        goal.setCurrentReductionPercentage(new BigDecimal("15.0"));
        goal.setHasActivityData(true);

        Badge badge = new Badge();
        badge.setName("Eco Starter");
        badge.setCategory("MILESTONE");
        badge.setTier("BRONZE");
        badge.setXpReward(50);

        UserBadge ub = new UserBadge();
        ub.setUser(alice);
        ub.setBadge(badge);
        ub.setEarnedAt(OffsetDateTime.now());

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(10L, from, to))
                .thenReturn(List.of(a2, a1));
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(10L)).thenReturn(List.of(goal));
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(10L)).thenReturn(List.of(ub));

        ExportFile file = exportService.exportPersonalReport("alice@example.com", from, to, null);

        assertThat(file.filename()).isEqualTo("Personal_Emission_Report.xlsx");
        assertThat(file.bytes()).isNotEmpty();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(5);
            assertThat(sheetNames(wb)).containsExactly(
                    "Report Summary",
                    "Emission Overview",
                    "Activity Details",
                    "Monthly Analysis",
                    "Goals & Achievements"
            );

            Sheet summary = wb.getSheet("Report Summary");
            assertThat(summary.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Alice Green");
            assertThat(summary.getRow(5).getCell(1).getStringCellValue()).isEqualTo("alice@example.com");
            // Total carbon emissions highlighted row
            assertThat(summary.getRow(10).getCell(3).getNumericCellValue()).isEqualTo(38.45);

            var overview = wb.getSheet("Emission Overview");
            assertThat(overview.getCTWorksheet().isSetAutoFilter()).isTrue();
            assertThat(overview.getPaneInformation().getHorizontalSplitPosition()).isGreaterThan((short) 0);

            Sheet activities = wb.getSheet("Activity Details");
            assertThat(activities.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Grid Electricity");
            assertThat(activities.getRow(4).getCell(7).getNumericCellValue()).isEqualTo(19.25);
            assertThat(activities.getRow(5).getCell(1).getStringCellValue()).isEqualTo("Petrol / Gasoline Car");
            assertThat(activities.getRow(6).getCell(7).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(activities.getRow(6).getCell(7).getCellFormula()).isEqualTo("SUM(H5:H6)");

            Sheet goalsSheet = wb.getSheet("Goals & Achievements");
            assertThat(goalsSheet.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Cut Commute Emissions");
        }
    }

    @Test
    void personalReportHandlesEmptyDatasetAndInvalidDateRangeAndFormulaSafety() throws Exception {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(10L)).thenReturn(List.of());
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(10L)).thenReturn(List.of());
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(10L)).thenReturn(List.of());

        ExportFile emptyFile = exportService.exportPersonalReport("alice@example.com", null, null, null);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(emptyFile.bytes()))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(5);
            Sheet activities = wb.getSheet("Activity Details");
            assertThat(activities.getRow(4).getCell(0).getStringCellValue()).contains("No emission activities");
        }

        // Formula injection safety: untrusted text starting with "=" stays a STRING cell
        ActivityLog malicious = activity(99L, alice, "SHOPPING", "=HYPERLINK(\"http://bad\")", "1", "item", "1.0", "1.0", LocalDate.of(2026, 11, 1));
        when(activityRepository.findAllByUserIdAndCategoryIgnoreCaseOrderByLogDateDescCreatedAtDesc(10L, "SHOPPING"))
                .thenReturn(List.of(malicious));

        ExportFile filteredFile = exportService.exportPersonalReport("alice@example.com", null, null, "shopping");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(filteredFile.bytes()))) {
            Cell nameCell = wb.getSheet("Activity Details").getRow(4).getCell(1);
            assertThat(nameCell.getCellType()).isEqualTo(CellType.STRING);
        }

        // Invalid range -> 400 BAD_REQUEST
        assertThatThrownBy(() -> exportService.exportPersonalReport(
                "alice@example.com", LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void personalReportHandlesLargeDatasetEfficiently() throws Exception {
        List<ActivityLog> many = new ArrayList<>();
        LocalDate base = LocalDate.of(2026, 1, 1);
        for (int i = 0; i < 600; i++) {
            many.add(activity((long) i, alice, "TRANSPORTATION", "bus_ride",
                    "10", "km", "0.0890", "0.8900", base.plusDays(i % 300)));
        }
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(10L)).thenReturn(many);
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(10L)).thenReturn(List.of());
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(10L)).thenReturn(List.of());

        ExportFile file = exportService.exportPersonalReport("alice@example.com", null, null, null);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
            Sheet actSheet = wb.getSheet("Activity Details");
            assertThat(actSheet.getLastRowNum()).isEqualTo(604); // 4 header/banner rows + 600 rows + 1 total row
            assertThat(wb.getSheet("Report Summary").getRow(10).getCell(3).getNumericCellValue()).isEqualTo(534.0);
        }
    }

    @Test
    void organizationAllEmployeesReportMatchesAnalyticsAndExportsAllSheets() throws Exception {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);

        OrganizationAnalyticsResponse analytics = new OrganizationAnalyticsResponse(
                100L, "Acme Eco Corp", from, to, "MONTHLY", null,
                1L, 1L, new BigDecimal("50.00"), new BigDecimal("50.00"),
                new EmployeeEmissionHighlight(10L, "Alice Green", "alice@example.com", new BigDecimal("50.00")),
                new EmployeeEmissionHighlight(10L, "Alice Green", "alice@example.com", new BigDecimal("50.00")),
                List.of(),
                List.of(),
                List.of(new MonthlyEmissionResponse(YearMonth.of(2026, 11), new BigDecimal("50.00"))),
                List.of(
                        new CategoryEmissionResponse("TRANSPORTATION", new BigDecimal("30.00")),
                        new CategoryEmissionResponse("ENERGY", new BigDecimal("20.00")),
                        new CategoryEmissionResponse("FOOD", BigDecimal.ZERO),
                        new CategoryEmissionResponse("SHOPPING", BigDecimal.ZERO),
                        new CategoryEmissionResponse("WASTE", BigDecimal.ZERO)
                ),
                List.of(new OrganizationEmployeeEmissionRow(
                        10L, "EMP-001", "Engineering", "Alice Green", "alice@example.com", true,
                        new BigDecimal("50.00"), new BigDecimal("30.00"), new BigDecimal("20.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 100.0
                ))
        );

        ActivityLog a1 = activity(1L, alice, "TRANSPORTATION", "petrol_car", "100", "km", "0.3000", "30.0000", LocalDate.of(2026, 11, 5));
        ActivityLog a2 = activity(2L, alice, "ENERGY", "grid_electricity", "50", "kWh", "0.4000", "20.0000", LocalDate.of(2026, 11, 12));

        when(organizationAuthService.getCurrentOrganization("org@acme.com")).thenReturn(acme);
        when(organizationAnalyticsService.getAnalyticsForOrganization(acme, "MONTHLY", null, null, null))
                .thenReturn(analytics);
        when(activityRepository.findAllByOrganizationIdAndLogDateBetween(100L, from, to))
                .thenReturn(List.of(a2, a1));
        when(employeeRepository.findAllByOrganizationId(100L)).thenReturn(List.of(aliceEmp));

        ExportFile file = exportService.exportOrganizationAllEmployeesReport("org@acme.com", "MONTHLY", null, null);
        assertThat(file.filename()).isEqualTo("Organization_Emission_Report.xlsx");

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
            assertThat(sheetNames(wb)).containsExactly(
                    "Report Summary",
                    "Emission Overview",
                    "Employee Summary",
                    "Activity Details",
                    "Monthly Analysis"
            );
            assertThat(wb.getSheet("Report Summary").getRow(11).getCell(3).getNumericCellValue()).isEqualTo(50.0);
            Sheet empSheet = wb.getSheet("Employee Summary");
            assertThat(empSheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("Alice Green");
            assertThat(empSheet.getRow(4).getCell(11).getNumericCellValue()).isEqualTo(50.0);
            assertThat(wb.getSheet("Activity Details").getRow(4).getCell(1).getStringCellValue()).isEqualTo("Alice Green");
        }
    }

    @Test
    void organizationEmployeeExportBlocksCrossOrganizationAccess() {
        when(organizationAuthService.getCurrentOrganization("org@acme.com")).thenReturn(acme);
        when(employeeRepository.findByUserIdAndOrganizationId(20L, 100L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> exportService.exportOrganizationEmployeeReport(
                "org@acme.com", bob.getId(), "MONTHLY", null, null))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    ResponseStatusException rse = (ResponseStatusException) ex;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                });

        verify(activityRepository, never()).findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(20L), any(), any());
    }

    @Test
    void adminExportsReturnNotFoundForUnknownUserOrOrganization() {
        when(userRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> exportService.exportAdminUserReport(999L, null, null, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        when(organizationRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> exportService.exportAdminOrganizationReport(999L, "MONTHLY", null, null, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void adminOrganizationExportAndOrgEmployeeExportReturnExpectedFilenamesAndHeaders() {
        // Test controller headers & security context delegation
        EmissionReportExportService mockExport = mock(EmissionReportExportService.class);
        byte[] dummy = new byte[]{1, 2, 3};

        AnalyticsController analyticsController = new AnalyticsController(mock(AnalyticsService.class));
        analyticsController.setExportService(mockExport);
        when(mockExport.exportPersonalReport("alice@example.com", null, null, null))
                .thenReturn(new ExportFile("Personal_Emission_Report.xlsx", dummy));
        Authentication auth = new UsernamePasswordAuthenticationToken("alice@example.com", null, List.of());
        ResponseEntity<byte[]> personalResp = analyticsController.exportPersonalReport(auth, null, null, null);
        assertThat(personalResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(personalResp.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Personal_Emission_Report.xlsx");
        assertThat(personalResp.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(personalResp.getHeaders().getContentType().toString())
                .isEqualTo(EmissionReportExportService.XLSX_MEDIA_TYPE);

        AdminController adminController = new AdminController(mock(AdminService.class));
        adminController.setExportService(mockExport);
        when(mockExport.exportAdminUserReport(10L, null, null, null))
                .thenReturn(new ExportFile("User_Emission_Report.xlsx", dummy));
        ResponseEntity<byte[]> adminUserResp = adminController.exportUserReport(10L, null, null, null);
        assertThat(adminUserResp.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("User_Emission_Report.xlsx");

        AdminOrganizationController adminOrgController = new AdminOrganizationController(mock(AdminOrganizationService.class));
        adminOrgController.setExportService(mockExport);
        when(mockExport.exportAdminOrganizationReport(100L, "MONTHLY", null, null, null))
                .thenReturn(new ExportFile("Organization_Emission_Report.xlsx", dummy));
        ResponseEntity<byte[]> adminOrgResp = adminOrgController.exportOrganizationReport(100L, "MONTHLY", null, null, null);
        assertThat(adminOrgResp.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Organization_Emission_Report.xlsx");

        OrganizationController orgController = new OrganizationController(
                organizationAuthService, mock(OrganizationEmployeeService.class),
                organizationAnalyticsService, mock(OrganizationProfileService.class));
        orgController.setExportService(mockExport);
        when(mockExport.exportOrganizationEmployeeReport("org@acme.com", 10L, "MONTHLY", null, null))
                .thenReturn(new ExportFile("Employee_Emission_Report.xlsx", dummy));
        Authentication orgAuth = new UsernamePasswordAuthenticationToken("org@acme.com", null, List.of());
        ResponseEntity<byte[]> orgEmpResp = orgController.exportEmployeeReport(orgAuth, 10L, "MONTHLY", null, null);
        assertThat(orgEmpResp.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Employee_Emission_Report.xlsx");
    }

    @Test
    void allFiveReportTypesProduceStrictOoxmlValidWorkbooksWithCachedFormulasAndValidCharts() throws Exception {
        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);

        ActivityLog a1 = activity(1L, alice, "TRANSPORTATION", "petrol_car", "100", "km", "0.1920", "19.2000", LocalDate.of(2026, 10, 12));
        ActivityLog a2 = activity(2L, alice, "ENERGY", "grid_electricity", "50", "kWh", "0.3850", "19.2500", LocalDate.of(2026, 11, 5));

        OrganizationAnalyticsResponse empAnalytics = new OrganizationAnalyticsResponse(
                100L, "Acme Eco Corp", from, to, "CUSTOM", 10L,
                1L, 1L, new BigDecimal("38.45"), new BigDecimal("38.45"),
                new EmployeeEmissionHighlight(10L, "Alice Green", "alice@example.com", new BigDecimal("38.45")),
                new EmployeeEmissionHighlight(10L, "Alice Green", "alice@example.com", new BigDecimal("38.45")),
                List.of(), List.of(),
                List.of(
                        new MonthlyEmissionResponse(YearMonth.of(2026, 10), new BigDecimal("19.20")),
                        new MonthlyEmissionResponse(YearMonth.of(2026, 11), new BigDecimal("19.25"))
                ),
                List.of(
                        new CategoryEmissionResponse("TRANSPORTATION", new BigDecimal("19.20")),
                        new CategoryEmissionResponse("ENERGY", new BigDecimal("19.25"))
                ),
                List.of(new OrganizationEmployeeEmissionRow(
                        10L, "EMP-001", "Engineering", "Alice Green", "alice@example.com", true,
                        new BigDecimal("38.45"), new BigDecimal("19.20"), new BigDecimal("19.25"),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 100.0
                ))
        );

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(userRepository.findById(10L)).thenReturn(Optional.of(alice));
        when(organizationRepository.findById(100L)).thenReturn(Optional.of(acme));
        when(organizationAuthService.getCurrentOrganization("org@acme.com")).thenReturn(acme);
        when(employeeRepository.findByUserIdWithOrganization(10L)).thenReturn(Optional.of(aliceEmp));
        when(employeeRepository.findByUserIdAndOrganizationId(10L, 100L)).thenReturn(Optional.of(aliceEmp));
        when(employeeRepository.findAllByOrganizationId(100L)).thenReturn(List.of(aliceEmp));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(10L, from, to))
                .thenReturn(List.of(a2, a1));
        when(activityRepository.findAllByOrganizationIdAndLogDateBetween(100L, from, to))
                .thenReturn(List.of(a2, a1));
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(10L)).thenReturn(List.of());
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(10L)).thenReturn(List.of());
        when(organizationAnalyticsService.getAnalyticsForOrganization(eq(acme), eq("CUSTOM"), eq(from), eq(to), isNull()))
                .thenReturn(empAnalytics);
        when(organizationAnalyticsService.getAnalyticsForOrganization(eq(acme), eq("CUSTOM"), eq(from), eq(to), eq(10L)))
                .thenReturn(empAnalytics);

        List<ExportFile> reports = List.of(
                exportService.exportPersonalReport("alice@example.com", from, to, null),
                exportService.exportAdminUserReport(10L, from, to, null),
                exportService.exportAdminOrganizationReport(100L, "CUSTOM", from, to, null),
                exportService.exportOrganizationAllEmployeesReport("org@acme.com", "CUSTOM", from, to),
                exportService.exportOrganizationEmployeeReport("org@acme.com", 10L, "CUSTOM", from, to)
        );

        for (ExportFile file : reports) {
            assertStrictOoxmlIntegrity(file);
        }
    }

    private void assertStrictOoxmlIntegrity(ExportFile file) throws Exception {
        // 1. Validate raw OOXML entries inside zip
        int chartCount = 0;
        boolean foundStyles = false;
        try (var zis = new java.util.zip.ZipInputStream(new ByteArrayInputStream(file.bytes()))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (!name.endsWith(".xml") && !name.endsWith(".rels")) continue;
                String xml = new String(zis.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

                // Never allow empty XML attribute values like val=""
                assertThat(xml)
                        .as(file.filename() + " -> " + name + " must not contain empty val=\"\"")
                        .doesNotContain("val=\"\"");

                if (name.equals("xl/styles.xml")) {
                    foundStyles = true;
                    assertThat(xml)
                            .as(file.filename() + " styles.xml must not emit bogus patternType=\"none\" fills with fgColor")
                            .doesNotContain("<patternFill patternType=\"none\"><fgColor");
                    // All fgColor rgb attributes must be 8-digit ARGB hex
                    var matcher = java.util.regex.Pattern.compile("rgb=\"([^\"]+)\"").matcher(xml);
                    while (matcher.find()) {
                        assertThat(matcher.group(1))
                                .as(file.filename() + " styles.xml color must be 8-digit ARGB")
                                .matches("[0-9A-Fa-f]{8}");
                    }
                }

                if (name.startsWith("xl/charts/chart") && name.endsWith(".xml")) {
                    chartCount++;
                    assertThat(xml)
                            .as(file.filename() + " " + name + " must not contain empty <c:cat/> or <c:val/>")
                            .doesNotContain("<c:cat/>")
                            .doesNotContain("<c:val/>");
                    assertThat(xml)
                            .as(file.filename() + " " + name + " must have explicit <c:strRef> and <c:numRef>")
                            .contains("<c:strRef>")
                            .contains("<c:numRef>");
                    assertThat(xml)
                            .as(file.filename() + " " + name + " must use positive axis IDs")
                            .contains("<c:axId val=\"100001\"/>")
                            .contains("<c:axId val=\"100002\"/>")
                            .doesNotContain("<c:axId val=\"0\"/>");
                    assertThat(xml)
                            .as(file.filename() + " " + name + " must have explicit <c:grouping")
                            .contains("<c:grouping ");
                }
            }
        }
        assertThat(foundStyles).isTrue();
        assertThat(chartCount).as(file.filename() + " should include embedded charts").isGreaterThanOrEqualTo(2);

        // 2. Reopen with XSSFWorkbook and verify every formula has a cached numeric value
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(5);
            for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                Sheet sheet = wb.getSheetAt(s);
                for (Row row : sheet) {
                    for (Cell cell : row) {
                        if (cell.getCellType() == CellType.FORMULA) {
                            assertThat(cell.getCachedFormulaResultType())
                                    .as(file.filename() + " formula cached result at " + sheet.getSheetName() + "!" + cell.getAddress())
                                    .isEqualTo(CellType.NUMERIC);
                        }
                    }
                }
            }
        }
    }

    private List<String> sheetNames(XSSFWorkbook wb) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            names.add(wb.getSheetName(i));
        }
        return names;
    }

    private ActivityLog activity(
            Long id, User user, String category, String type,
            String qty, String unit, String factor, String co2, LocalDate date) {
        ActivityLog a = new ActivityLog();
        a.setId(id);
        a.setUser(user);
        a.setCategory(category);
        a.setActivityType(type);
        a.setQuantity(new BigDecimal(qty));
        a.setUnit(unit);
        a.setEmissionFactorSnapshot(new BigDecimal(factor));
        a.setCo2eKg(new BigDecimal(co2));
        a.setLogDate(date);
        return a;
    }
}
