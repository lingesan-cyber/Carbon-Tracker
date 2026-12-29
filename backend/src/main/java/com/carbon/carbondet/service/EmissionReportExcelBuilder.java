package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.EmissionReportData.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xddf.usermodel.*;
import org.apache.poi.xddf.usermodel.chart.*;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Generates professionally formatted, multi-worksheet .xlsx emission reports
 * using Apache POI, styled to match the Carbon Tracker emerald/forest palette.
 */
@Component
public class EmissionReportExcelBuilder {

    private static final String FONT_NAME = "Calibri";
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("MMM yyyy");

    // Brand colors (RGB)
    private static final byte[] RGB_BANNER = rgb(0x06, 0x4E, 0x3B);       // Emerald 900
    private static final byte[] RGB_BANNER_SUB = rgb(0x04, 0x78, 0x57);   // Emerald 700
    private static final byte[] RGB_TABLE_HEADER = rgb(0x05, 0x96, 0x69); // Emerald 600
    private static final byte[] RGB_SECTION_BG = rgb(0xEC, 0xFD, 0xF5);   // Emerald 50
    private static final byte[] RGB_TOTAL_BG = rgb(0xD1, 0xFA, 0xE5);     // Emerald 100
    private static final byte[] RGB_ZEBRA = rgb(0xF8, 0xFA, 0xFC);        // Slate 50
    private static final byte[] RGB_LABEL_BG = rgb(0xF1, 0xF5, 0xF9);     // Slate 100
    private static final byte[] RGB_BORDER = rgb(0xCB, 0xD5, 0xE1);       // Slate 300
    private static final byte[] RGB_DARK_TEXT = rgb(0x0F, 0x17, 0x2A);    // Slate 900
    private static final byte[] RGB_MUTED_TEXT = rgb(0x47, 0x55, 0x69);   // Slate 600
    private static final byte[] RGB_WHITE = rgb(0xFF, 0xFF, 0xFF);
    private static final byte[] RGB_CHART_PRIMARY = rgb(0x05, 0x96, 0x69);
    private static final byte[] RGB_CHART_LINE = rgb(0x06, 0x5F, 0x46);
    private static final byte[] RGB_STATUS_OK_BG = rgb(0xDC, 0xFC, 0xE7);
    private static final byte[] RGB_STATUS_OK_FG = rgb(0x16, 0x65, 0x34);
    private static final byte[] RGB_STATUS_WARN_BG = rgb(0xFE, 0xF3, 0xC7);
    private static final byte[] RGB_STATUS_WARN_FG = rgb(0x92, 0x40, 0x0E);
    private static final byte[] RGB_STATUS_BAD_BG = rgb(0xFF, 0xE4, 0xE6);
    private static final byte[] RGB_STATUS_BAD_FG = rgb(0x9F, 0x12, 0x39);

    public byte[] buildUserReport(UserReport report) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(wb);

            buildUserSummarySheet(wb, styles, report);
            buildEmissionOverviewSheet(wb, styles, report.categories(), report.totalEmissionsKg(),
                    report.reportTitle() + " — Category Breakdown", report.periodLabel());
            buildUserActivitiesSheet(wb, styles, report.activities(), report.totalEmissionsKg(),
                    report.reportTitle() + " — Activity Details", report.periodLabel());
            buildMonthlyAnalysisSheet(wb, styles, report.monthly(), report.totalEmissionsKg(),
                    report.reportTitle() + " — Monthly Analysis", report.periodLabel());
            buildGoalsAndBadgesSheet(wb, styles, report.goals(), report.badges(),
                    report.reportTitle() + " — Goals & Achievements", report.periodLabel());

            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.setActiveSheet(0);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate user emission Excel report", ex);
        }
    }

    public byte[] buildOrganizationReport(OrganizationReport report) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(wb);

            buildOrgSummarySheet(wb, styles, report);
            buildEmissionOverviewSheet(wb, styles, report.categories(), report.totalEmissionsKg(),
                    report.organizationName() + " — Category Breakdown", report.periodLabel());
            buildEmployeeSummarySheet(wb, styles, report.employees(), report.totalEmissionsKg(),
                    report.organizationName() + " — Employee Emission Summary", report.periodLabel());
            buildOrgActivitiesSheet(wb, styles, report.activities(), report.totalEmissionsKg(),
                    report.organizationName() + " — All Employee Activities", report.periodLabel());
            buildMonthlyAnalysisSheet(wb, styles, report.monthly(), report.totalEmissionsKg(),
                    report.organizationName() + " — Monthly Analysis", report.periodLabel());

            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.setActiveSheet(0);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate organization emission Excel report", ex);
        }
    }

    // -------------------------------------------------------------------------
    // Worksheet Builders — User / Employee
    // -------------------------------------------------------------------------

    private void buildUserSummarySheet(XSSFWorkbook wb, Styles s, UserReport r) {
        XSSFSheet sheet = createSheet(wb, "Report Summary");
        int[] widths = initWidths(6);

        int rowIdx = writeBanner(sheet, s, r.reportTitle(), r.subtitle(), 5);
        rowIdx++;

        // Section A: Profile Details
        rowIdx = writeSectionHeader(sheet, s, rowIdx, "PROFILE & REPORTING INFORMATION", 5);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Full Name", safe(r.name()), "Report Generated", r.generatedAt().format(DATE_TIME_FMT), widths);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Email Address", safe(r.email()), "Reporting Period", safe(r.periodLabel()), widths);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Role", safe(r.role()), "Account Status", r.active() ? "Active" : "Inactive", widths);
        if (r.organizationName() != null && !r.organizationName().isBlank()) {
            rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Organization", safe(r.organizationName()),
                    "Department", safeOrDash(r.department()), widths);
            rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Employee Code", safeOrDash(r.employeeCode()),
                    "Location", safeOrDash(r.location()), widths);
        } else {
            String filterVal = (r.categoryFilter() == null || r.categoryFilter().isBlank() || "ALL".equalsIgnoreCase(r.categoryFilter()))
                    ? "All Categories" : r.categoryFilter();
            rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Location", safeOrDash(r.location()), "Category Filter", filterVal, widths);
        }
        rowIdx++;

        // Section B: Key Emission Metrics
        rowIdx = writeSectionHeader(sheet, s, rowIdx, "KEY EMISSION STATISTICS", 5);

        Row totalRow = sheet.createRow(rowIdx++);
        totalRow.setHeightInPoints(28);
        setCell(totalRow, 0, "Total Carbon Emissions (kg CO₂e)", s.totalLabel);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx - 1, rowIdx - 1, 0, 2));
        applyBorderRegion(sheet, rowIdx - 1, rowIdx - 1, 0, 2, s.totalLabel);
        setNumberCell(totalRow, 3, r.totalEmissionsKg(), s.totalEmission);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx - 1, rowIdx - 1, 3, 5));
        applyBorderRegion(sheet, rowIdx - 1, rowIdx - 1, 3, 5, s.totalEmission);

        rowIdx = writeMetricPairRow(sheet, s, rowIdx,
                "Total Logged Activities", BigDecimal.valueOf(r.totalActivities()), s.intCell,
                "Average per Activity (kg CO₂e)", r.averageEmissionKg(), s.emissionCell);

        rowIdx = writeKeyValueRow(sheet, s, rowIdx,
                "Highest Emission Category", safeOrDash(r.highestCategory()),
                "Highest Category Total (kg CO₂e)", formatNumberPlain(r.highestCategoryEmissionsKg()) + " kg CO₂e", widths);

        long completedGoals = r.goals().stream()
                .filter(g -> "COMPLETED".equalsIgnoreCase(g.status()) || "ACHIEVED".equalsIgnoreCase(g.predictionStatus()))
                .count();
        rowIdx = writeKeyValueRow(sheet, s, rowIdx,
                "Sustainability Goals", r.goals().size() + " total (" + completedGoals + " achieved)",
                "Earned Badges", String.valueOf(r.badges().size()), widths);

        rowIdx++;
        // Section C: Top Categories Snapshot
        rowIdx = writeSectionHeader(sheet, s, rowIdx, "EMISSION SNAPSHOT BY CATEGORY", 5);
        String[] snapHeaders = {"Category", "Activities", "Total (kg CO₂e)", "Share (%)", "Avg / Activity (kg CO₂e)", "Unit"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, snapHeaders, widths);
        for (int i = 0; i < r.categories().size(); i++) {
            CategoryRow c = r.categories().get(i);
            boolean zebra = i % 2 == 1;
            Row row = sheet.createRow(rowIdx++);
            row.setHeightInPoints(20);
            setCell(row, 0, safe(c.displayName()), zebra ? s.textZebraBold : s.textBold);
            setIntCell(row, 1, c.activityCount(), zebra ? s.intZebra : s.intCell);
            setNumberCell(row, 2, c.totalCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
            setPercentCell(row, 3, c.sharePercent(), zebra ? s.percentZebra : s.percentCell);
            setNumberCell(row, 4, c.avgCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
            setCell(row, 5, "kg CO₂e", zebra ? s.mutedZebra : s.muted);
        }

        // Set balanced summary widths
        sheet.setColumnWidth(0, 28 * 256);
        sheet.setColumnWidth(1, 20 * 256);
        sheet.setColumnWidth(2, 18 * 256);
        sheet.setColumnWidth(3, 28 * 256);
        sheet.setColumnWidth(4, 24 * 256);
        sheet.setColumnWidth(5, 16 * 256);

        sheet.createFreezePane(0, 3);
    }

    // -------------------------------------------------------------------------
    // Worksheet Builders — Organization
    // -------------------------------------------------------------------------

    private void buildOrgSummarySheet(XSSFWorkbook wb, Styles s, OrganizationReport r) {
        XSSFSheet sheet = createSheet(wb, "Report Summary");
        int[] widths = initWidths(6);

        int rowIdx = writeBanner(sheet, s, r.reportTitle(), r.subtitle(), 5);
        rowIdx++;

        rowIdx = writeSectionHeader(sheet, s, rowIdx, "ORGANIZATION & REPORTING DETAILS", 5);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Organization Name", safe(r.organizationName()), "Report Generated", r.generatedAt().format(DATE_TIME_FMT), widths);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Organization Email", safe(r.organizationEmail()), "Reporting Period", safe(r.periodLabel()), widths);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Industry", safeOrDash(r.industry()), "Account Status", safe(r.status()), widths);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Contact Email", safeOrDash(r.contactEmail()), "Contact Phone", safeOrDash(r.contactPhone()), widths);
        rowIdx = writeKeyValueRow(sheet, s, rowIdx, "Location", safeOrDash(r.location()), "Organization ID", "#" + r.organizationId(), widths);
        rowIdx++;

        rowIdx = writeSectionHeader(sheet, s, rowIdx, "ORGANIZATION EMISSION STATISTICS", 5);

        Row totalRow = sheet.createRow(rowIdx++);
        totalRow.setHeightInPoints(28);
        setCell(totalRow, 0, "Total Organization Emissions (kg CO₂e)", s.totalLabel);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx - 1, rowIdx - 1, 0, 2));
        applyBorderRegion(sheet, rowIdx - 1, rowIdx - 1, 0, 2, s.totalLabel);
        setNumberCell(totalRow, 3, r.totalEmissionsKg(), s.totalEmission);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx - 1, rowIdx - 1, 3, 5));
        applyBorderRegion(sheet, rowIdx - 1, rowIdx - 1, 3, 5, s.totalEmission);

        rowIdx = writeMetricPairRow(sheet, s, rowIdx,
                "Total Employees (Active: " + r.activeEmployees() + ")", BigDecimal.valueOf(r.totalEmployees()), s.intCell,
                "Avg Emissions / Employee (kg CO₂e)", r.averageEmissionsPerEmployeeKg(), s.emissionCell);

        rowIdx = writeMetricPairRow(sheet, s, rowIdx,
                "Total Logged Activities", BigDecimal.valueOf(r.totalActivities()), s.intCell,
                "Highest Category Total (kg CO₂e)", r.highestCategoryEmissionsKg(), s.emissionCell);

        rowIdx = writeKeyValueRow(sheet, s, rowIdx,
                "Highest Emitter", safeOrDash(r.highestEmployeeName()) + (r.highestEmployeeEmissionsKg() != null ? " (" + formatNumberPlain(r.highestEmployeeEmissionsKg()) + " kg CO₂e)" : ""),
                "Lowest Emitter", safeOrDash(r.lowestEmployeeName()) + (r.lowestEmployeeEmissionsKg() != null ? " (" + formatNumberPlain(r.lowestEmployeeEmissionsKg()) + " kg CO₂e)" : ""),
                widths);

        rowIdx++;
        rowIdx = writeSectionHeader(sheet, s, rowIdx, "ORGANIZATION EMISSIONS BY CATEGORY", 5);
        String[] snapHeaders = {"Category", "Activities", "Total (kg CO₂e)", "Share (%)", "Avg / Activity (kg CO₂e)", "Unit"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, snapHeaders, widths);
        for (int i = 0; i < r.categories().size(); i++) {
            CategoryRow c = r.categories().get(i);
            boolean zebra = i % 2 == 1;
            Row row = sheet.createRow(rowIdx++);
            row.setHeightInPoints(20);
            setCell(row, 0, safe(c.displayName()), zebra ? s.textZebraBold : s.textBold);
            setIntCell(row, 1, c.activityCount(), zebra ? s.intZebra : s.intCell);
            setNumberCell(row, 2, c.totalCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
            setPercentCell(row, 3, c.sharePercent(), zebra ? s.percentZebra : s.percentCell);
            setNumberCell(row, 4, c.avgCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
            setCell(row, 5, "kg CO₂e", zebra ? s.mutedZebra : s.muted);
        }

        sheet.setColumnWidth(0, 30 * 256);
        sheet.setColumnWidth(1, 20 * 256);
        sheet.setColumnWidth(2, 18 * 256);
        sheet.setColumnWidth(3, 28 * 256);
        sheet.setColumnWidth(4, 26 * 256);
        sheet.setColumnWidth(5, 16 * 256);

        sheet.createFreezePane(0, 3);
    }

    // -------------------------------------------------------------------------
    // Shared Worksheets
    // -------------------------------------------------------------------------

    private void buildEmissionOverviewSheet(
            XSSFWorkbook wb, Styles s, List<CategoryRow> categories, BigDecimal totalKg,
            String title, String periodLabel) {
        XSSFSheet sheet = createSheet(wb, "Emission Overview");
        int[] widths = initWidths(5);

        int rowIdx = writeBanner(sheet, s, title, "Period: " + safe(periodLabel) + "  |  All emission values in kg CO₂e", 4);
        rowIdx++;

        int headerRow = rowIdx;
        String[] headers = {"Category", "Activity Count", "Total Emissions (kg CO₂e)", "Share of Total (%)", "Avg per Activity (kg CO₂e)"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, headers, widths);
        int dataStart = rowIdx;

        if (categories.isEmpty()) {
            rowIdx = writeEmptyRow(sheet, s, rowIdx, 5, "No category emissions recorded for the selected period.");
        } else {
            for (int i = 0; i < categories.size(); i++) {
                CategoryRow c = categories.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(21);
                setTrackedCell(row, 0, safe(c.displayName()), zebra ? s.textZebraBold : s.textBold, widths);
                setIntCell(row, 1, c.activityCount(), zebra ? s.intZebra : s.intCell);
                setNumberCell(row, 2, c.totalCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
                setPercentCell(row, 3, c.sharePercent(), zebra ? s.percentZebra : s.percentCell);
                setNumberCell(row, 4, c.avgCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
            }
            int dataEnd = rowIdx - 1;

            Row totalRow = sheet.createRow(rowIdx++);
            totalRow.setHeightInPoints(24);
            setCell(totalRow, 0, "TOTAL EMISSIONS", s.totalLabel);
            setFormulaCell(totalRow, 1, "SUM(B" + (dataStart + 1) + ":B" + (dataEnd + 1) + ")", s.totalInt);
            setFormulaCell(totalRow, 2, "SUM(C" + (dataStart + 1) + ":C" + (dataEnd + 1) + ")", s.totalEmission);
            setPercentCell(totalRow, 3, totalKg.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0, s.totalPercent);
            setCell(totalRow, 4, "", s.totalLabel);

            // AutoFilter & Freeze
            sheet.setAutoFilter(new CellRangeAddress(headerRow, dataEnd, 0, 4));
            sheet.createFreezePane(0, headerRow + 1);

            // Add Category Bar Chart when there is positive data
            if (totalKg.compareTo(BigDecimal.ZERO) > 0 && categories.size() >= 1) {
                addColumnChart(sheet, "Emissions by Category (kg CO₂e)",
                        "Category", "kg CO₂e",
                        dataStart, dataEnd, 0, 2,
                        6, headerRow, 15, headerRow + 17);
            }
        }

        applyColumnWidths(sheet, widths, 16, 36);
        if (categories.isEmpty()) {
            sheet.createFreezePane(0, headerRow + 1);
        }
    }

    private void buildUserActivitiesSheet(
            XSSFWorkbook wb, Styles s, List<ActivityRow> activities, BigDecimal totalKg,
            String title, String periodLabel) {
        XSSFSheet sheet = createSheet(wb, "Activity Details");
        int[] widths = initWidths(8);

        int rowIdx = writeBanner(sheet, s, title,
                "Period: " + safe(periodLabel) + "  |  Records: " + activities.size() + "  |  Units: kg CO₂e", 7);
        rowIdx++;

        int headerRow = rowIdx;
        String[] headers = {"#", "Activity Name", "Category", "Date", "Quantity", "Unit",
                "Emission Factor (kg CO₂e/unit)", "Calculated CO₂e (kg CO₂e)"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, headers, widths);
        int dataStart = rowIdx;

        if (activities.isEmpty()) {
            rowIdx = writeEmptyRow(sheet, s, rowIdx, 8, "No emission activities found for the selected period.");
        } else {
            for (int i = 0; i < activities.size(); i++) {
                ActivityRow a = activities.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);
                setIntCell(row, 0, i + 1, zebra ? s.intZebra : s.intCell);
                setTrackedCell(row, 1, safe(a.activityName()), zebra ? s.textZebraBold : s.textBold, widths);
                setTrackedCell(row, 2, safe(a.categoryLabel()), zebra ? s.textZebra : s.text, widths);
                setDateCell(row, 3, a.logDate(), zebra ? s.dateZebra : s.dateCell);
                setNumberCell(row, 4, a.quantity(), zebra ? s.qtyZebra : s.qtyCell);
                setTrackedCell(row, 5, safe(a.unit()), zebra ? s.textZebra : s.text, widths);
                setNumberCell(row, 6, a.emissionFactor(), zebra ? s.factorZebra : s.factorCell);
                setNumberCell(row, 7, a.co2eKg(), zebra ? s.emissionZebra : s.emissionCell);
            }
            int dataEnd = rowIdx - 1;

            Row totalRow = sheet.createRow(rowIdx);
            totalRow.setHeightInPoints(24);
            setCell(totalRow, 0, "", s.totalLabel);
            setCell(totalRow, 1, "TOTAL (" + activities.size() + " activities)", s.totalLabel);
            for (int col = 2; col <= 6; col++) {
                setCell(totalRow, col, "", s.totalLabel);
            }
            setFormulaCell(totalRow, 7, "SUM(H" + (dataStart + 1) + ":H" + (dataEnd + 1) + ")", s.totalEmission);

            sheet.setAutoFilter(new CellRangeAddress(headerRow, dataEnd, 0, 7));
        }

        sheet.createFreezePane(0, headerRow + 1);
        applyColumnWidths(sheet, widths, 12, 38);
        sheet.setColumnWidth(0, 7 * 256);
    }

    private void buildOrgActivitiesSheet(
            XSSFWorkbook wb, Styles s, List<OrganizationActivityRow> activities, BigDecimal totalKg,
            String title, String periodLabel) {
        XSSFSheet sheet = createSheet(wb, "Activity Details");
        int[] widths = initWidths(11);

        int rowIdx = writeBanner(sheet, s, title,
                "Period: " + safe(periodLabel) + "  |  Records: " + activities.size() + "  |  Units: kg CO₂e", 10);
        rowIdx++;

        int headerRow = rowIdx;
        String[] headers = {"#", "Employee Name", "Employee Email", "Department",
                "Activity Name", "Category", "Date", "Quantity", "Unit",
                "Emission Factor (kg CO₂e/unit)", "Calculated CO₂e (kg CO₂e)"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, headers, widths);
        int dataStart = rowIdx;

        if (activities.isEmpty()) {
            rowIdx = writeEmptyRow(sheet, s, rowIdx, 11, "No employee emission activities found for the selected period.");
        } else {
            for (int i = 0; i < activities.size(); i++) {
                OrganizationActivityRow a = activities.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);
                setIntCell(row, 0, i + 1, zebra ? s.intZebra : s.intCell);
                setTrackedCell(row, 1, safe(a.employeeName()), zebra ? s.textZebraBold : s.textBold, widths);
                setTrackedCell(row, 2, safe(a.employeeEmail()), zebra ? s.textZebra : s.text, widths);
                setTrackedCell(row, 3, safeOrDash(a.department()), zebra ? s.textZebra : s.text, widths);
                setTrackedCell(row, 4, safe(a.activityName()), zebra ? s.textZebra : s.text, widths);
                setTrackedCell(row, 5, safe(a.categoryLabel()), zebra ? s.textZebra : s.text, widths);
                setDateCell(row, 6, a.logDate(), zebra ? s.dateZebra : s.dateCell);
                setNumberCell(row, 7, a.quantity(), zebra ? s.qtyZebra : s.qtyCell);
                setTrackedCell(row, 8, safe(a.unit()), zebra ? s.textZebra : s.text, widths);
                setNumberCell(row, 9, a.emissionFactor(), zebra ? s.factorZebra : s.factorCell);
                setNumberCell(row, 10, a.co2eKg(), zebra ? s.emissionZebra : s.emissionCell);
            }
            int dataEnd = rowIdx - 1;

            Row totalRow = sheet.createRow(rowIdx);
            totalRow.setHeightInPoints(24);
            setCell(totalRow, 0, "", s.totalLabel);
            setCell(totalRow, 1, "TOTAL (" + activities.size() + " activities)", s.totalLabel);
            for (int col = 2; col <= 9; col++) {
                setCell(totalRow, col, "", s.totalLabel);
            }
            setFormulaCell(totalRow, 10, "SUM(K" + (dataStart + 1) + ":K" + (dataEnd + 1) + ")", s.totalEmission);

            sheet.setAutoFilter(new CellRangeAddress(headerRow, dataEnd, 0, 10));
        }

        sheet.createFreezePane(0, headerRow + 1);
        applyColumnWidths(sheet, widths, 12, 34);
        sheet.setColumnWidth(0, 7 * 256);
    }

    private void buildMonthlyAnalysisSheet(
            XSSFWorkbook wb, Styles s, List<MonthlyRow> monthly, BigDecimal totalKg,
            String title, String periodLabel) {
        XSSFSheet sheet = createSheet(wb, "Monthly Analysis");
        int[] widths = initWidths(6);

        int rowIdx = writeBanner(sheet, s, title,
                "Period: " + safe(periodLabel) + "  |  Month-wise trends in kg CO₂e", 5);
        rowIdx++;

        int headerRow = rowIdx;
        String[] headers = {"Month", "Activity Count", "Total Emissions (kg CO₂e)",
                "Share (%)", "MoM Change (kg CO₂e)", "MoM Change (%)"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, headers, widths);
        int dataStart = rowIdx;

        if (monthly.isEmpty()) {
            rowIdx = writeEmptyRow(sheet, s, rowIdx, 6, "No monthly emission data available for the selected period.");
        } else {
            for (int i = 0; i < monthly.size(); i++) {
                MonthlyRow m = monthly.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);
                setTrackedCell(row, 0, m.month().format(MONTH_FMT), zebra ? s.textZebraBold : s.textBold, widths);
                setIntCell(row, 1, m.activityCount(), zebra ? s.intZebra : s.intCell);
                setNumberCell(row, 2, m.totalCo2Kg(), zebra ? s.emissionZebra : s.emissionCell);
                setPercentCell(row, 3, m.sharePercent(), zebra ? s.percentZebra : s.percentCell);
                if (m.momChangeKg() == null) {
                    setCell(row, 4, "—", zebra ? s.mutedZebra : s.muted);
                } else {
                    setNumberCell(row, 4, m.momChangeKg(), zebra ? s.signedZebra : s.signedCell);
                }
                if (m.momChangePercent() == null) {
                    setCell(row, 5, "—", zebra ? s.mutedZebra : s.muted);
                } else {
                    setPercentCell(row, 5, m.momChangePercent(), zebra ? s.percentZebra : s.percentCell);
                }
            }
            int dataEnd = rowIdx - 1;

            Row totalRow = sheet.createRow(rowIdx++);
            totalRow.setHeightInPoints(24);
            setCell(totalRow, 0, "TOTAL", s.totalLabel);
            setFormulaCell(totalRow, 1, "SUM(B" + (dataStart + 1) + ":B" + (dataEnd + 1) + ")", s.totalInt);
            setFormulaCell(totalRow, 2, "SUM(C" + (dataStart + 1) + ":C" + (dataEnd + 1) + ")", s.totalEmission);
            setPercentCell(totalRow, 3, totalKg.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0, s.totalPercent);
            setCell(totalRow, 4, "", s.totalLabel);
            setCell(totalRow, 5, "", s.totalLabel);

            sheet.setAutoFilter(new CellRangeAddress(headerRow, dataEnd, 0, 5));

            if (totalKg.compareTo(BigDecimal.ZERO) > 0 && monthly.size() >= 1) {
                addLineOrColumnChart(sheet, "Monthly Emission Trend (kg CO₂e)",
                        "Month", "kg CO₂e",
                        dataStart, dataEnd, 0, 2,
                        monthly.size() > 1,
                        7, headerRow, 16, headerRow + 17);
            }
        }

        sheet.createFreezePane(0, headerRow + 1);
        applyColumnWidths(sheet, widths, 15, 28);
    }

    private void buildEmployeeSummarySheet(
            XSSFWorkbook wb, Styles s, List<EmployeeSummaryRow> employees, BigDecimal totalKg,
            String title, String periodLabel) {
        XSSFSheet sheet = createSheet(wb, "Employee Summary");
        int[] widths = initWidths(14);

        int rowIdx = writeBanner(sheet, s, title,
                "Period: " + safe(periodLabel) + "  |  Employees: " + employees.size() + "  |  Units: kg CO₂e", 13);
        rowIdx++;

        int headerRow = rowIdx;
        String[] headers = {"Employee Name", "Email", "Employee Code", "Department", "Status",
                "Activities", "Transport (kg CO₂e)", "Electricity (kg CO₂e)", "Food (kg CO₂e)",
                "Shopping (kg CO₂e)", "Waste (kg CO₂e)", "Total Emissions (kg CO₂e)", "Share (%)", "vs Org Avg"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, headers, widths);
        int dataStart = rowIdx;

        if (employees.isEmpty()) {
            rowIdx = writeEmptyRow(sheet, s, rowIdx, 14, "No employees found in this organization.");
        } else {
            for (int i = 0; i < employees.size(); i++) {
                EmployeeSummaryRow e = employees.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);
                setTrackedCell(row, 0, safe(e.name()), zebra ? s.textZebraBold : s.textBold, widths);
                setTrackedCell(row, 1, safe(e.email()), zebra ? s.textZebra : s.text, widths);
                setTrackedCell(row, 2, safeOrDash(e.employeeCode()), zebra ? s.textZebra : s.text, widths);
                setTrackedCell(row, 3, safeOrDash(e.department()), zebra ? s.textZebra : s.text, widths);
                setCell(row, 4, e.active() ? "Active" : "Inactive", e.active() ? s.statusOk : s.statusBad);
                setIntCell(row, 5, e.activityCount(), zebra ? s.intZebra : s.intCell);
                setNumberCell(row, 6, e.transportKg(), zebra ? s.emissionZebra : s.emissionCell);
                setNumberCell(row, 7, e.electricityKg(), zebra ? s.emissionZebra : s.emissionCell);
                setNumberCell(row, 8, e.foodKg(), zebra ? s.emissionZebra : s.emissionCell);
                setNumberCell(row, 9, e.shoppingKg(), zebra ? s.emissionZebra : s.emissionCell);
                setNumberCell(row, 10, e.wasteKg(), zebra ? s.emissionZebra : s.emissionCell);
                setNumberCell(row, 11, e.totalKg(), zebra ? s.emissionZebraBold : s.emissionBold);
                setPercentCell(row, 12, e.contributionPercent(), zebra ? s.percentZebra : s.percentCell);
                setCell(row, 13, safe(e.vsAverageLabel()),
                        "Above Avg".equals(e.vsAverageLabel()) ? s.statusWarn : s.statusOk);
            }
            int dataEnd = rowIdx - 1;

            Row totalRow = sheet.createRow(rowIdx++);
            totalRow.setHeightInPoints(24);
            setCell(totalRow, 0, "ORGANIZATION TOTAL", s.totalLabel);
            for (int col = 1; col <= 4; col++) {
                setCell(totalRow, col, "", s.totalLabel);
            }
            setFormulaCell(totalRow, 5, "SUM(F" + (dataStart + 1) + ":F" + (dataEnd + 1) + ")", s.totalInt);
            setFormulaCell(totalRow, 6, "SUM(G" + (dataStart + 1) + ":G" + (dataEnd + 1) + ")", s.totalEmission);
            setFormulaCell(totalRow, 7, "SUM(H" + (dataStart + 1) + ":H" + (dataEnd + 1) + ")", s.totalEmission);
            setFormulaCell(totalRow, 8, "SUM(I" + (dataStart + 1) + ":I" + (dataEnd + 1) + ")", s.totalEmission);
            setFormulaCell(totalRow, 9, "SUM(J" + (dataStart + 1) + ":J" + (dataEnd + 1) + ")", s.totalEmission);
            setFormulaCell(totalRow, 10, "SUM(K" + (dataStart + 1) + ":K" + (dataEnd + 1) + ")", s.totalEmission);
            setFormulaCell(totalRow, 11, "SUM(L" + (dataStart + 1) + ":L" + (dataEnd + 1) + ")", s.totalEmission);
            setPercentCell(totalRow, 12, totalKg.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0, s.totalPercent);
            setCell(totalRow, 13, "", s.totalLabel);

            sheet.setAutoFilter(new CellRangeAddress(headerRow, dataEnd, 0, 13));

            if (totalKg.compareTo(BigDecimal.ZERO) > 0) {
                int chartEndRow = Math.min(dataEnd, dataStart + 14);
                int chartTopRow = rowIdx + 2;
                addColumnChart(sheet, "Top Employees by Emissions (kg CO₂e)",
                        "Employee", "kg CO₂e",
                        dataStart, chartEndRow, 0, 11,
                        0, chartTopRow, 10, chartTopRow + 16);
            }
        }

        sheet.createFreezePane(0, headerRow + 1);
        applyColumnWidths(sheet, widths, 12, 32);
    }

    private void buildGoalsAndBadgesSheet(
            XSSFWorkbook wb, Styles s, List<GoalRow> goals, List<BadgeRow> badges,
            String title, String periodLabel) {
        XSSFSheet sheet = createSheet(wb, "Goals & Achievements");
        int[] widths = initWidths(13);

        int rowIdx = writeBanner(sheet, s, title,
                "Sustainability Goals & Earned Badges  |  Reference Period: " + safe(periodLabel), 12);
        rowIdx++;

        // Goals table
        rowIdx = writeSectionHeader(sheet, s, rowIdx, "SUSTAINABILITY GOALS & PROGRESS", 12);
        int goalHeaderRow = rowIdx;
        String[] goalHeaders = {"Goal Title", "Category", "Status", "Prediction",
                "Start Date", "End Date", "Baseline (kg CO₂e)", "Target Reduction (%)",
                "Target (kg CO₂e)", "Current (kg CO₂e)", "Current Reduction (%)", "Progress (%)", "Days Left"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, goalHeaders, widths);
        int goalDataStart = rowIdx;

        if (goals.isEmpty()) {
            rowIdx = writeEmptyRow(sheet, s, rowIdx, 13, "No sustainability goals recorded yet.");
        } else {
            for (int i = 0; i < goals.size(); i++) {
                GoalRow g = goals.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);
                setTrackedCell(row, 0, safe(g.title()), zebra ? s.textZebraBold : s.textBold, widths);
                setTrackedCell(row, 1, safe(g.categoryLabel()), zebra ? s.textZebra : s.text, widths);
                setCell(row, 2, safe(g.status()), statusStyle(s, g.status()));
                setCell(row, 3, safe(g.predictionStatus()), statusStyle(s, g.predictionStatus()));
                setDateCell(row, 4, g.startDate(), zebra ? s.dateZebra : s.dateCell);
                setDateCell(row, 5, g.endDate(), zebra ? s.dateZebra : s.dateCell);
                setNumberCell(row, 6, g.baselineKg(), zebra ? s.emissionZebra : s.emissionCell);
                setPercentCell(row, 7, g.targetReductionPercent() != null ? g.targetReductionPercent().doubleValue() : 0.0,
                        zebra ? s.percentZebra : s.percentCell);
                setNumberCell(row, 8, g.targetEmissionsKg(), zebra ? s.emissionZebra : s.emissionCell);
                if (g.currentEmissionsKg() != null) {
                    setNumberCell(row, 9, g.currentEmissionsKg(), zebra ? s.emissionZebra : s.emissionCell);
                } else {
                    setCell(row, 9, "Awaiting data", zebra ? s.mutedZebra : s.muted);
                }
                setPercentCell(row, 10, g.currentReductionPercent() != null ? g.currentReductionPercent().doubleValue() : 0.0,
                        zebra ? s.percentZebra : s.percentCell);
                setPercentCell(row, 11, g.completionPercent() != null ? g.completionPercent().doubleValue() : 0.0,
                        zebra ? s.percentZebra : s.percentCell);
                setIntCell(row, 12, g.daysRemaining(), zebra ? s.intZebra : s.intCell);
            }
            sheet.setAutoFilter(new CellRangeAddress(goalHeaderRow, rowIdx - 1, 0, 12));
        }

        rowIdx++;
        // Badges table
        rowIdx = writeSectionHeader(sheet, s, rowIdx, "EARNED ACHIEVEMENT BADGES", 4);
        String[] badgeHeaders = {"Badge Name", "Category", "Tier", "XP Reward", "Earned Date"};
        rowIdx = writeTableHeader(sheet, s, rowIdx, badgeHeaders, widths);
        if (badges.isEmpty()) {
            writeEmptyRow(sheet, s, rowIdx, 5, "No badges earned yet.");
        } else {
            for (int i = 0; i < badges.size(); i++) {
                BadgeRow b = badges.get(i);
                boolean zebra = i % 2 == 1;
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);
                setTrackedCell(row, 0, safe(b.name()), zebra ? s.textZebraBold : s.textBold, widths);
                setTrackedCell(row, 1, safe(b.category()), zebra ? s.textZebra : s.text, widths);
                setCell(row, 2, safe(b.tier()), zebra ? s.textZebra : s.text);
                setIntCell(row, 3, b.xpReward() != null ? b.xpReward() : 0, zebra ? s.intZebra : s.intCell);
                setDateCell(row, 4, b.earnedDate(), zebra ? s.dateZebra : s.dateCell);
            }
        }

        sheet.createFreezePane(0, Math.min(goalHeaderRow + 1, Math.max(goalDataStart, 3)));
        applyColumnWidths(sheet, widths, 13, 36);
    }

    // -------------------------------------------------------------------------
    // Native OOXML Charts
    // -------------------------------------------------------------------------

    private void addColumnChart(
            XSSFSheet sheet, String chartTitle, String xTitle, String yTitle,
            int dataStartRow, int dataEndRow, int labelCol, int valueCol,
            int anchorCol1, int anchorRow1, int anchorCol2, int anchorRow2) {
        try {
            XSSFDrawing drawing = sheet.createDrawingPatriarch();
            XSSFClientAnchor anchor = drawing.createAnchor(0, 0, 0, 0, anchorCol1, anchorRow1, anchorCol2, anchorRow2);
            XSSFChart chart = drawing.createChart(anchor);
            chart.setTitleText(chartTitle);
            chart.setTitleOverlay(false);

            XDDFCategoryAxis bottomAxis = chart.createCategoryAxis(AxisPosition.BOTTOM);
            bottomAxis.setTitle(xTitle);
            bottomAxis.setCrosses(AxisCrosses.AUTO_ZERO);
            bottomAxis.setMajorTickMark(AxisTickMark.OUT);
            bottomAxis.setMinorTickMark(AxisTickMark.NONE);
            bottomAxis.setTickLabelPosition(AxisTickLabelPosition.NEXT_TO);

            XDDFValueAxis leftAxis = chart.createValueAxis(AxisPosition.LEFT);
            leftAxis.setTitle(yTitle);
            leftAxis.setCrosses(AxisCrosses.AUTO_ZERO);
            leftAxis.setCrossBetween(AxisCrossBetween.BETWEEN);
            leftAxis.setMajorTickMark(AxisTickMark.OUT);
            leftAxis.setMinorTickMark(AxisTickMark.NONE);
            leftAxis.setTickLabelPosition(AxisTickLabelPosition.NEXT_TO);

            XDDFDataSource<String> labels = XDDFDataSourcesFactory.fromStringCellRange(
                    sheet, new CellRangeAddress(dataStartRow, dataEndRow, labelCol, labelCol));
            XDDFNumericalDataSource<Double> values = XDDFDataSourcesFactory.fromNumericCellRange(
                    sheet, new CellRangeAddress(dataStartRow, dataEndRow, valueCol, valueCol));

            XDDFBarChartData data = (XDDFBarChartData) chart.createData(ChartTypes.BAR, bottomAxis, leftAxis);
            data.setBarDirection(BarDirection.COL);
            data.setBarGrouping(BarGrouping.CLUSTERED);
            data.setVaryColors(false);
            XDDFBarChartData.Series series = (XDDFBarChartData.Series) data.addSeries(labels, values);
            series.setTitle("Emissions (kg CO₂e)", null);

            // Plot BEFORE modifying XML/shape properties so POI preserves cat/val references
            chart.plot(data);
            normalizeBarChartXml(chart);
            try {
                styleSolidFill(series, RGB_CHART_PRIMARY);
            } catch (Exception ignored) {
                // Keep valid chart even if optional fill styling is unavailable
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build column chart", ex);
        }
    }

    private void addLineOrColumnChart(
            XSSFSheet sheet, String chartTitle, String xTitle, String yTitle,
            int dataStartRow, int dataEndRow, int labelCol, int valueCol,
            boolean useLine,
            int anchorCol1, int anchorRow1, int anchorCol2, int anchorRow2) {
        if (!useLine) {
            addColumnChart(sheet, chartTitle, xTitle, yTitle, dataStartRow, dataEndRow,
                    labelCol, valueCol, anchorCol1, anchorRow1, anchorCol2, anchorRow2);
            return;
        }
        try {
            XSSFDrawing drawing = sheet.createDrawingPatriarch();
            XSSFClientAnchor anchor = drawing.createAnchor(0, 0, 0, 0, anchorCol1, anchorRow1, anchorCol2, anchorRow2);
            XSSFChart chart = drawing.createChart(anchor);
            chart.setTitleText(chartTitle);
            chart.setTitleOverlay(false);

            XDDFCategoryAxis bottomAxis = chart.createCategoryAxis(AxisPosition.BOTTOM);
            bottomAxis.setTitle(xTitle);
            bottomAxis.setCrosses(AxisCrosses.AUTO_ZERO);
            bottomAxis.setMajorTickMark(AxisTickMark.OUT);
            bottomAxis.setMinorTickMark(AxisTickMark.NONE);
            bottomAxis.setTickLabelPosition(AxisTickLabelPosition.NEXT_TO);

            XDDFValueAxis leftAxis = chart.createValueAxis(AxisPosition.LEFT);
            leftAxis.setTitle(yTitle);
            leftAxis.setCrosses(AxisCrosses.AUTO_ZERO);
            leftAxis.setCrossBetween(AxisCrossBetween.BETWEEN);
            leftAxis.setMajorTickMark(AxisTickMark.OUT);
            leftAxis.setMinorTickMark(AxisTickMark.NONE);
            leftAxis.setTickLabelPosition(AxisTickLabelPosition.NEXT_TO);

            XDDFDataSource<String> labels = XDDFDataSourcesFactory.fromStringCellRange(
                    sheet, new CellRangeAddress(dataStartRow, dataEndRow, labelCol, labelCol));
            XDDFNumericalDataSource<Double> values = XDDFDataSourcesFactory.fromNumericCellRange(
                    sheet, new CellRangeAddress(dataStartRow, dataEndRow, valueCol, valueCol));

            XDDFLineChartData data = (XDDFLineChartData) chart.createData(ChartTypes.LINE, bottomAxis, leftAxis);
            data.setGrouping(Grouping.STANDARD);
            data.setVaryColors(false);
            XDDFLineChartData.Series series = (XDDFLineChartData.Series) data.addSeries(labels, values);
            series.setTitle("Emissions (kg CO₂e)", null);

            // Plot BEFORE styling series properties to prevent POI 5.4.1 from dropping <c:cat>/<c:val>
            chart.plot(data);

            var plotArea = chart.getCTChart().getPlotArea();
            if (plotArea.sizeOfLineChartArray() > 0) {
                var ctLineChart = plotArea.getLineChartArray(0);
                var grouping = ctLineChart.getGrouping() != null
                        ? ctLineChart.getGrouping() : ctLineChart.addNewGrouping();
                grouping.setVal(org.openxmlformats.schemas.drawingml.x2006.chart.STGrouping.STANDARD);
                if (!ctLineChart.isSetVaryColors()) {
                    ctLineChart.addNewVaryColors().setVal(false);
                }
                if (ctLineChart.sizeOfSerArray() > 0) {
                    var ctSer = ctLineChart.getSerArray(0);
                    if (!ctSer.isSetSmooth()) {
                        ctSer.addNewSmooth().setVal(false);
                    } else {
                        ctSer.getSmooth().setVal(false);
                    }
                    // POI 5.4.1 emits an invalid empty <c:size val=""/> inside <c:marker> on line charts.
                    // Remove the invalid default marker element cleanly; lines render validly in Excel.
                    if (ctSer.isSetMarker()) {
                        ctSer.unsetMarker();
                    }
                }
            }
            ensurePositiveAxisIds(chart);
            try {
                var plotArea2 = chart.getCTChart().getPlotArea();
                if (plotArea2.sizeOfLineChartArray() > 0
                        && plotArea2.getLineChartArray(0).sizeOfSerArray() > 0) {
                    var ctSer = plotArea2.getLineChartArray(0).getSerArray(0);
                    var spPr = ctSer.isSetSpPr() ? ctSer.getSpPr() : ctSer.addNewSpPr();
                    var ln = spPr.isSetLn() ? spPr.getLn() : spPr.addNewLn();
                    ln.setW(28575);
                    var solid = ln.isSetSolidFill() ? ln.getSolidFill() : ln.addNewSolidFill();
                    var srgb = solid.isSetSrgbClr() ? solid.getSrgbClr() : solid.addNewSrgbClr();
                    srgb.setVal(RGB_CHART_LINE);
                }
            } catch (Exception ignored) {
                // Keep valid chart even if optional line color styling is unavailable
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build monthly trend chart", ex);
        }
    }

    private void normalizeBarChartXml(XSSFChart chart) {
        var plotArea = chart.getCTChart().getPlotArea();
        if (plotArea.sizeOfBarChartArray() > 0) {
            var ctBar = plotArea.getBarChartArray(0);
            if (!ctBar.isSetGrouping()) {
                ctBar.addNewGrouping().setVal(
                        org.openxmlformats.schemas.drawingml.x2006.chart.STBarGrouping.CLUSTERED);
            }
            if (!ctBar.isSetVaryColors()) {
                ctBar.addNewVaryColors().setVal(false);
            }
        }
        ensurePositiveAxisIds(chart);
    }

    /**
     * Microsoft Excel requires strictly positive, matching axis IDs (axId / crossAx).
     * Apache POI's XDDF defaults to 0 and 1, which can trigger Excel repair prompts.
     */
    private void ensurePositiveAxisIds(XSSFChart chart) {
        final long catAxId = 100001L;
        final long valAxId = 100002L;
        var plotArea = chart.getCTChart().getPlotArea();
        if (plotArea.sizeOfBarChartArray() > 0) {
            var bc = plotArea.getBarChartArray(0);
            if (bc.sizeOfAxIdArray() >= 2) {
                bc.getAxIdArray(0).setVal(catAxId);
                bc.getAxIdArray(1).setVal(valAxId);
            }
        }
        if (plotArea.sizeOfLineChartArray() > 0) {
            var lc = plotArea.getLineChartArray(0);
            if (lc.sizeOfAxIdArray() >= 2) {
                lc.getAxIdArray(0).setVal(catAxId);
                lc.getAxIdArray(1).setVal(valAxId);
            }
        }
        if (plotArea.sizeOfCatAxArray() > 0) {
            var catAx = plotArea.getCatAxArray(0);
            catAx.getAxId().setVal(catAxId);
            catAx.getCrossAx().setVal(valAxId);
            if (!catAx.isSetAuto()) {
                catAx.addNewAuto().setVal(true);
            } else {
                catAx.getAuto().setVal(true);
            }
        }
        if (plotArea.sizeOfValAxArray() > 0) {
            var valAx = plotArea.getValAxArray(0);
            valAx.getAxId().setVal(valAxId);
            valAx.getCrossAx().setVal(catAxId);
        }
    }

    private void styleSolidFill(XDDFChartData.Series series, byte[] color) {
        XDDFSolidFillProperties fill = new XDDFSolidFillProperties(XDDFColor.from(color));
        XDDFShapeProperties props = series.getShapeProperties();
        if (props == null) {
            props = new XDDFShapeProperties();
        }
        props.setFillProperties(fill);
        series.setShapeProperties(props);
    }

    // -------------------------------------------------------------------------
    // Layout & Cell Helpers
    // -------------------------------------------------------------------------

    private XSSFSheet createSheet(XSSFWorkbook wb, String name) {
        XSSFSheet sheet = wb.createSheet(name);
        sheet.setDisplayGridlines(true);
        sheet.setFitToPage(true);
        PrintSetup ps = sheet.getPrintSetup();
        ps.setLandscape(true);
        ps.setFitWidth((short) 1);
        ps.setFitHeight((short) 0);
        return sheet;
    }

    private int writeBanner(XSSFSheet sheet, Styles s, String title, String subtitle, int lastCol) {
        Row titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(34);
        Cell tCell = titleRow.createCell(0);
        tCell.setCellValue(safe(title));
        tCell.setCellStyle(s.bannerTitle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, lastCol));
        applyFillRegion(sheet, 0, 0, lastCol, s.bannerTitle);

        Row subRow = sheet.createRow(1);
        subRow.setHeightInPoints(20);
        Cell sCell = subRow.createCell(0);
        sCell.setCellValue(safe(subtitle));
        sCell.setCellStyle(s.bannerSubtitle);
        sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, lastCol));
        applyFillRegion(sheet, 1, 0, lastCol, s.bannerSubtitle);
        return 2;
    }

    private int writeSectionHeader(XSSFSheet sheet, Styles s, int rowIdx, String text, int lastCol) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(22);
        Cell c = row.createCell(0);
        c.setCellValue(safe(text));
        c.setCellStyle(s.sectionHeader);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, lastCol));
        applyBorderRegion(sheet, rowIdx, rowIdx, 0, lastCol, s.sectionHeader);
        return rowIdx + 1;
    }

    private int writeKeyValueRow(
            XSSFSheet sheet, Styles s, int rowIdx,
            String key1, String val1, String key2, String val2, int[] widths) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(21);
        setCell(row, 0, key1, s.kvLabel);
        setCell(row, 1, val1, s.kvValue);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 1, 2));
        applyBorderRegion(sheet, rowIdx, rowIdx, 1, 2, s.kvValue);

        setCell(row, 3, key2, s.kvLabel);
        setCell(row, 4, val2, s.kvValue);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 4, 5));
        applyBorderRegion(sheet, rowIdx, rowIdx, 4, 5, s.kvValue);
        return rowIdx + 1;
    }

    private int writeMetricPairRow(
            XSSFSheet sheet, Styles s, int rowIdx,
            String label1, BigDecimal val1, CellStyle style1,
            String label2, BigDecimal val2, CellStyle style2) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(22);
        setCell(row, 0, label1, s.kvLabel);
        setNumberCell(row, 1, val1, style1);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 1, 2));
        applyBorderRegion(sheet, rowIdx, rowIdx, 1, 2, style1);

        setCell(row, 3, label2, s.kvLabel);
        setNumberCell(row, 4, val2, style2);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 4, 5));
        applyBorderRegion(sheet, rowIdx, rowIdx, 4, 5, style2);
        return rowIdx + 1;
    }

    private int writeTableHeader(XSSFSheet sheet, Styles s, int rowIdx, String[] headers, int[] widths) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(26);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(s.tableHeader);
            if (i < widths.length) {
                widths[i] = Math.max(widths[i], headers[i].length() + 3);
            }
        }
        return rowIdx + 1;
    }

    private int writeEmptyRow(XSSFSheet sheet, Styles s, int rowIdx, int colCount, String message) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(26);
        Cell cell = row.createCell(0);
        cell.setCellValue(message);
        cell.setCellStyle(s.emptyState);
        if (colCount > 1) {
            sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, colCount - 1));
            applyBorderRegion(sheet, rowIdx, rowIdx, 0, colCount - 1, s.emptyState);
        }
        return rowIdx + 1;
    }

    private void applyFillRegion(XSSFSheet sheet, int rowIdx, int colStart, int colEnd, CellStyle style) {
        Row row = sheet.getRow(rowIdx);
        for (int c = colStart + 1; c <= colEnd; c++) {
            Cell cell = row.getCell(c);
            if (cell == null) cell = row.createCell(c);
            cell.setCellStyle(style);
        }
    }

    private void applyBorderRegion(XSSFSheet sheet, int rowStart, int rowEnd, int colStart, int colEnd, CellStyle style) {
        for (int r = rowStart; r <= rowEnd; r++) {
            Row row = sheet.getRow(r);
            if (row == null) row = sheet.createRow(r);
            for (int c = colStart; c <= colEnd; c++) {
                Cell cell = row.getCell(c);
                if (cell == null) cell = row.createCell(c);
                cell.setCellStyle(style);
            }
        }
    }

    private void setCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(safe(value));
        cell.setCellStyle(style);
    }

    private void setTrackedCell(Row row, int col, String value, CellStyle style, int[] widths) {
        String s = safe(value);
        setCell(row, col, s, style);
        if (col < widths.length) {
            widths[col] = Math.max(widths[col], s.length() + 3);
        }
    }

    private void setNumberCell(Row row, int col, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value.doubleValue() : 0.0);
        cell.setCellStyle(style);
    }

    private void setIntCell(Row row, int col, long value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue((double) value);
        cell.setCellStyle(style);
    }

    private void setPercentCell(Row row, int col, double percentValue, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(percentValue / 100.0);
        cell.setCellStyle(style);
    }

    private void setDateCell(Row row, int col, LocalDate date, CellStyle style) {
        Cell cell = row.createCell(col);
        if (date != null) {
            cell.setCellValue(date);
        } else {
            cell.setCellValue("—");
        }
        cell.setCellStyle(style);
    }

    private void setFormulaCell(Row row, int col, String formula, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellFormula(formula);
        cell.setCellStyle(style);
    }

    private CellStyle statusStyle(Styles s, String status) {
        String u = status == null ? "" : status.toUpperCase();
        return switch (u) {
            case "ACTIVE", "COMPLETED", "ACHIEVED", "ON_TRACK" -> s.statusOk;
            case "PAUSED", "AT_RISK", "INSUFFICIENT_DATA" -> s.statusWarn;
            case "FAILED", "EXPIRED", "OFF_TRACK", "INACTIVE" -> s.statusBad;
            default -> s.text;
        };
    }

    private int[] initWidths(int count) {
        return new int[count];
    }

    private void applyColumnWidths(XSSFSheet sheet, int[] widths, int minChars, int maxChars) {
        for (int i = 0; i < widths.length; i++) {
            int clamped = Math.max(minChars, Math.min(maxChars, widths[i]));
            sheet.setColumnWidth(i, clamped * 256);
        }
    }

    private static String safe(String value) {
        if (value == null) return "";
        // Strip null bytes / disallowed XML control chars for clean OOXML serialization
        return value.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "");
    }

    private static String safeOrDash(String value) {
        if (value == null || value.isBlank()) return "—";
        return safe(value.trim());
    }

    private static String formatNumberPlain(BigDecimal val) {
        if (val == null) return "0.00";
        return String.format("%.2f", val.doubleValue());
    }

    private static byte[] rgb(int r, int g, int b) {
        return new byte[]{(byte) r, (byte) g, (byte) b};
    }

    private static XSSFColor argbColor(byte[] rgb) {
        // OOXML styles.xml requires 8-digit ARGB hex (FFxxxxxx), not 6-digit RGB
        byte[] argb = new byte[]{(byte) 0xFF, rgb[0], rgb[1], rgb[2]};
        return new XSSFColor(argb, null);
    }

    // -------------------------------------------------------------------------
    // Styles Registry
    // -------------------------------------------------------------------------

    private static final class Styles {
        final XSSFCellStyle bannerTitle;
        final XSSFCellStyle bannerSubtitle;
        final XSSFCellStyle sectionHeader;
        final XSSFCellStyle tableHeader;
        final XSSFCellStyle kvLabel;
        final XSSFCellStyle kvValue;
        final XSSFCellStyle text;
        final XSSFCellStyle textBold;
        final XSSFCellStyle textZebra;
        final XSSFCellStyle textZebraBold;
        final XSSFCellStyle muted;
        final XSSFCellStyle mutedZebra;
        final XSSFCellStyle intCell;
        final XSSFCellStyle intZebra;
        final XSSFCellStyle qtyCell;
        final XSSFCellStyle qtyZebra;
        final XSSFCellStyle factorCell;
        final XSSFCellStyle factorZebra;
        final XSSFCellStyle emissionCell;
        final XSSFCellStyle emissionBold;
        final XSSFCellStyle emissionZebra;
        final XSSFCellStyle emissionZebraBold;
        final XSSFCellStyle signedCell;
        final XSSFCellStyle signedZebra;
        final XSSFCellStyle percentCell;
        final XSSFCellStyle percentZebra;
        final XSSFCellStyle dateCell;
        final XSSFCellStyle dateZebra;
        final XSSFCellStyle totalLabel;
        final XSSFCellStyle totalInt;
        final XSSFCellStyle totalEmission;
        final XSSFCellStyle totalPercent;
        final XSSFCellStyle statusOk;
        final XSSFCellStyle statusWarn;
        final XSSFCellStyle statusBad;
        final XSSFCellStyle emptyState;

        Styles(XSSFWorkbook wb) {
            DataFormat fmt = wb.createDataFormat();
            short intFmt = fmt.getFormat("#,##0");
            short dec2Fmt = fmt.getFormat("#,##0.00");
            short signedDec2Fmt = fmt.getFormat("+#,##0.00;-#,##0.00;0.00");
            short dec4Fmt = fmt.getFormat("#,##0.0000");
            short pctFmt = fmt.getFormat("0.0%");
            short dateFmt = fmt.getFormat("yyyy-mm-dd");

            XSSFFont fBanner = font(wb, 16, true, RGB_WHITE);
            XSSFFont fBannerSub = font(wb, 10, false, rgb(0xD1, 0xFA, 0xE5));
            XSSFFont fSection = font(wb, 10, true, RGB_BANNER);
            XSSFFont fHeader = font(wb, 10, true, RGB_WHITE);
            XSSFFont fBody = font(wb, 10, false, RGB_DARK_TEXT);
            XSSFFont fBodyBold = font(wb, 10, true, RGB_DARK_TEXT);
            XSSFFont fMuted = font(wb, 10, false, RGB_MUTED_TEXT);
            XSSFFont fTotal = font(wb, 11, true, RGB_BANNER);
            XSSFFont fStatusOk = font(wb, 10, true, RGB_STATUS_OK_FG);
            XSSFFont fStatusWarn = font(wb, 10, true, RGB_STATUS_WARN_FG);
            XSSFFont fStatusBad = font(wb, 10, true, RGB_STATUS_BAD_FG);

            bannerTitle = base(wb, fBanner, RGB_BANNER, HorizontalAlignment.LEFT, false);
            bannerTitle.setIndention((short) 1);

            bannerSubtitle = base(wb, fBannerSub, RGB_BANNER_SUB, HorizontalAlignment.LEFT, false);
            bannerSubtitle.setIndention((short) 1);

            sectionHeader = base(wb, fSection, RGB_SECTION_BG, HorizontalAlignment.LEFT, true);
            sectionHeader.setBottomBorderColor(argbColor(RGB_TABLE_HEADER));
            sectionHeader.setBorderBottom(BorderStyle.MEDIUM);
            sectionHeader.setIndention((short) 1);

            tableHeader = base(wb, fHeader, RGB_TABLE_HEADER, HorizontalAlignment.CENTER, true);
            tableHeader.setWrapText(true);

            kvLabel = base(wb, fBodyBold, RGB_LABEL_BG, HorizontalAlignment.LEFT, true);
            kvValue = base(wb, fBody, RGB_WHITE, HorizontalAlignment.LEFT, true);

            text = base(wb, fBody, RGB_WHITE, HorizontalAlignment.LEFT, true);
            textBold = base(wb, fBodyBold, RGB_WHITE, HorizontalAlignment.LEFT, true);
            textZebra = base(wb, fBody, RGB_ZEBRA, HorizontalAlignment.LEFT, true);
            textZebraBold = base(wb, fBodyBold, RGB_ZEBRA, HorizontalAlignment.LEFT, true);

            muted = base(wb, fMuted, RGB_WHITE, HorizontalAlignment.CENTER, true);
            mutedZebra = base(wb, fMuted, RGB_ZEBRA, HorizontalAlignment.CENTER, true);

            intCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.RIGHT, intFmt);
            intZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.RIGHT, intFmt);

            qtyCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.RIGHT, dec2Fmt);
            qtyZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.RIGHT, dec2Fmt);

            factorCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.RIGHT, dec4Fmt);
            factorZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.RIGHT, dec4Fmt);

            emissionCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.RIGHT, dec2Fmt);
            emissionBold = formatted(wb, fBodyBold, RGB_WHITE, HorizontalAlignment.RIGHT, dec2Fmt);
            emissionZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.RIGHT, dec2Fmt);
            emissionZebraBold = formatted(wb, fBodyBold, RGB_ZEBRA, HorizontalAlignment.RIGHT, dec2Fmt);

            signedCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.RIGHT, signedDec2Fmt);
            signedZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.RIGHT, signedDec2Fmt);

            percentCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.RIGHT, pctFmt);
            percentZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.RIGHT, pctFmt);

            dateCell = formatted(wb, fBody, RGB_WHITE, HorizontalAlignment.CENTER, dateFmt);
            dateZebra = formatted(wb, fBody, RGB_ZEBRA, HorizontalAlignment.CENTER, dateFmt);

            totalLabel = totalStyle(wb, fTotal, HorizontalAlignment.LEFT, (short) 0);
            totalInt = totalStyle(wb, fTotal, HorizontalAlignment.RIGHT, intFmt);
            totalEmission = totalStyle(wb, fTotal, HorizontalAlignment.RIGHT, dec2Fmt);
            totalPercent = totalStyle(wb, fTotal, HorizontalAlignment.RIGHT, pctFmt);

            statusOk = base(wb, fStatusOk, RGB_STATUS_OK_BG, HorizontalAlignment.CENTER, true);
            statusWarn = base(wb, fStatusWarn, RGB_STATUS_WARN_BG, HorizontalAlignment.CENTER, true);
            statusBad = base(wb, fStatusBad, RGB_STATUS_BAD_BG, HorizontalAlignment.CENTER, true);

            emptyState = base(wb, fMuted, RGB_ZEBRA, HorizontalAlignment.CENTER, true);
        }

        private static XSSFFont font(XSSFWorkbook wb, int size, boolean bold, byte[] color) {
            XSSFFont f = wb.createFont();
            f.setFontName(FONT_NAME);
            f.setFontHeightInPoints((short) size);
            f.setBold(bold);
            f.setColor(argbColor(color));
            return f;
        }

        private static XSSFCellStyle base(
                XSSFWorkbook wb, XSSFFont f, byte[] bg, HorizontalAlignment align, boolean bordered) {
            XSSFCellStyle st = wb.createCellStyle();
            st.setFont(f);
            // Set pattern BEFORE color so POI doesn't emit bogus patternType="none" duplicate fills
            st.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            st.setFillForegroundColor(argbColor(bg));
            st.setAlignment(align);
            st.setVerticalAlignment(VerticalAlignment.CENTER);
            if (bordered) {
                XSSFColor borderColor = argbColor(RGB_BORDER);
                st.setBorderTop(BorderStyle.THIN);
                st.setBorderBottom(BorderStyle.THIN);
                st.setBorderLeft(BorderStyle.THIN);
                st.setBorderRight(BorderStyle.THIN);
                st.setTopBorderColor(borderColor);
                st.setBottomBorderColor(borderColor);
                st.setLeftBorderColor(borderColor);
                st.setRightBorderColor(borderColor);
            }
            return st;
        }

        private static XSSFCellStyle formatted(
                XSSFWorkbook wb, XSSFFont f, byte[] bg, HorizontalAlignment align, short dataFormat) {
            XSSFCellStyle st = base(wb, f, bg, align, true);
            st.setDataFormat(dataFormat);
            return st;
        }

        private static XSSFCellStyle totalStyle(
                XSSFWorkbook wb, XSSFFont f, HorizontalAlignment align, short dataFormat) {
            XSSFCellStyle st = base(wb, f, RGB_TOTAL_BG, align, true);
            XSSFColor dark = argbColor(RGB_BANNER);
            st.setBorderTop(BorderStyle.THIN);
            st.setBorderBottom(BorderStyle.DOUBLE);
            st.setTopBorderColor(dark);
            st.setBottomBorderColor(dark);
            if (dataFormat != 0) {
                st.setDataFormat(dataFormat);
            }
            return st;
        }
    }
}
