package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.DailyRoutine;
import com.carbon.carbondet.entity.DailyRoutineExecution;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.DailyRoutineExecutionRepository;
import com.carbon.carbondet.repository.DailyRoutineRepository;
import com.carbon.carbondet.repository.EmissionFactorRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Service
public class DailyRoutineService {

    private static final Logger log = LoggerFactory.getLogger(DailyRoutineService.class);

    private static final List<DayOfWeek> ALL_DAYS = List.of(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
            DayOfWeek.SUNDAY
    );

    private final DailyRoutineRepository routineRepository;
    private final DailyRoutineExecutionRepository executionRepository;
    private final ActivityLogRepository activityLogRepository;
    private final EmissionFactorRepository emissionFactorRepository;
    private final UserRepository userRepository;
    private final ActivityService activityService;
    private final NotificationService notificationService;
    private final TransactionTemplate requiresNewTemplate;

    private final AtomicBoolean schedulerRunning = new AtomicBoolean(false);

    @Value("${carbon.routines.timezone:UTC}")
    private String configuredTimezone = "UTC";

    @Value("${carbon.routines.run-on-startup:true}")
    private boolean runOnStartup = true;

    @Value("${carbon.routines.end-warning-days:3}")
    private int endWarningDays = 3;

    @Autowired
    public DailyRoutineService(
            DailyRoutineRepository routineRepository,
            DailyRoutineExecutionRepository executionRepository,
            ActivityLogRepository activityLogRepository,
            EmissionFactorRepository emissionFactorRepository,
            UserRepository userRepository,
            ActivityService activityService,
            @Autowired(required = false) NotificationService notificationService,
            PlatformTransactionManager transactionManager) {
        this.routineRepository = routineRepository;
        this.executionRepository = executionRepository;
        this.activityLogRepository = activityLogRepository;
        this.emissionFactorRepository = emissionFactorRepository;
        this.userRepository = userRepository;
        this.activityService = activityService;
        this.notificationService = notificationService;
        this.requiresNewTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // =========================================================================
    // USER CRUD & CONTROLS (strictly scoped to authenticated user)
    // =========================================================================

    @Transactional(readOnly = true)
    public DailyRoutineOverviewResponse getOverview(String email) {
        User user = requireUser(email);
        LocalDate today = currentDate();
        List<DailyRoutine> routines = routineRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId());

        Map<Long, String> todayStatusMap = new HashMap<>();
        for (DailyRoutineExecution exec : executionRepository.findAllByUserIdAndScheduledDate(user.getId(), today)) {
            todayStatusMap.put(exec.getRoutine().getId(), exec.getStatus());
        }

        List<DailyRoutineResponse> routineResponses = routines.stream()
                .map(r -> toResponse(r, today, todayStatusMap.get(r.getId())))
                .toList();

        long activeCount = routines.stream().filter(r -> "ACTIVE".equals(r.getStatus())).count();
        long pausedCount = routines.stream().filter(r -> "PAUSED".equals(r.getStatus())).count();
        long completedCount = routines.stream().filter(r -> "COMPLETED".equals(r.getStatus())).count();

        YearMonth currentMonth = YearMonth.from(today);
        long autoLoggedThisMonth = executionRepository.countByUserIdAndStatusAndScheduledDateBetween(
                user.getId(),
                "LOGGED",
                currentMonth.atDay(1),
                currentMonth.atEndOfMonth()
        );

        List<DailyRoutineOverviewResponse.UpcomingRoutineItem> upcoming = buildUpcomingItems(routines, today, todayStatusMap);

        DailyRoutineOverviewResponse.RoutineStats stats = new DailyRoutineOverviewResponse.RoutineStats(
                activeCount,
                pausedCount,
                completedCount,
                autoLoggedThisMonth,
                upcoming.size()
        );
        return new DailyRoutineOverviewResponse(routineResponses, stats, upcoming);
    }

    @Transactional(readOnly = true)
    public List<DailyRoutineResponse> listRoutines(String email) {
        User user = requireUser(email);
        LocalDate today = currentDate();
        Map<Long, String> todayStatusMap = new HashMap<>();
        for (DailyRoutineExecution exec : executionRepository.findAllByUserIdAndScheduledDate(user.getId(), today)) {
            todayStatusMap.put(exec.getRoutine().getId(), exec.getStatus());
        }
        return routineRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(r -> toResponse(r, today, todayStatusMap.get(r.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public DailyRoutineResponse getRoutine(String email, Long id) {
        User user = requireUser(email);
        DailyRoutine routine = requireOwnedRoutine(id, user.getId());
        LocalDate today = currentDate();
        String todayStatus = executionRepository.findByRoutineIdAndScheduledDate(routine.getId(), today)
                .map(DailyRoutineExecution::getStatus)
                .orElse(null);
        return toResponse(routine, today, todayStatus);
    }

    @Transactional
    public DailyRoutineResponse createRoutine(String email, DailyRoutineRequest request) {
        User user = requireUser(email);
        validateSchedule(request);
        ensureActiveFactorExists(request.category(), request.activityType(), request.unit());

        String frequency = normalizeFrequency(request.repeatFrequency());
        String daysCsv = formatDaysOfWeek(frequency, request.daysOfWeek());
        LocalDate today = currentDate();

        DailyRoutine routine = new DailyRoutine();
        routine.setUser(user);
        routine.setRoutineName(request.routineName().trim());
        routine.setCategory(request.category().trim().toUpperCase());
        routine.setActivityType(request.activityType().trim());
        routine.setQuantity(request.quantity());
        routine.setUnit(request.unit().trim());
        routine.setRepeatFrequency(frequency);
        routine.setDaysOfWeek(daysCsv);
        routine.setStartDate(request.startDate());
        routine.setEndDate(request.endDate());
        routine.setLoggingTime(request.loggingTime());
        routine.setAutoLogEnabled(request.autoLogEnabled() == null || request.autoLogEnabled());
        routine.setStatus(request.endDate() != null && today.isAfter(request.endDate()) ? "COMPLETED" : "ACTIVE");
        routine.setEndWarningNotified(false);

        DailyRoutine saved = routineRepository.save(routine);

        notifyInApp(
                user,
                "ROUTINE_CREATED",
                "Daily Routine Created",
                "Your routine \"" + saved.getRoutineName() + "\" has been scheduled successfully.",
                "routines.notifications.created",
                Map.of("routineName", saved.getRoutineName()),
                saved.getId(),
                "routine_created_" + saved.getId()
        );

        String todayStatus = executionRepository.findByRoutineIdAndScheduledDate(saved.getId(), today)
                .map(DailyRoutineExecution::getStatus)
                .orElse(null);
        return toResponse(saved, today, todayStatus);
    }

    @Transactional
    public DailyRoutineResponse updateRoutine(String email, Long id, DailyRoutineRequest request) {
        User user = requireUser(email);
        DailyRoutine routine = requireOwnedRoutine(id, user.getId());
        validateSchedule(request);
        ensureActiveFactorExists(request.category(), request.activityType(), request.unit());

        String frequency = normalizeFrequency(request.repeatFrequency());
        String daysCsv = formatDaysOfWeek(frequency, request.daysOfWeek());
        LocalDate today = currentDate();

        routine.setRoutineName(request.routineName().trim());
        routine.setCategory(request.category().trim().toUpperCase());
        routine.setActivityType(request.activityType().trim());
        routine.setQuantity(request.quantity());
        routine.setUnit(request.unit().trim());
        routine.setRepeatFrequency(frequency);
        routine.setDaysOfWeek(daysCsv);
        routine.setStartDate(request.startDate());
        routine.setEndDate(request.endDate());
        routine.setLoggingTime(request.loggingTime());
        if (request.autoLogEnabled() != null) {
            routine.setAutoLogEnabled(request.autoLogEnabled());
        }

        // If user extended an already-completed routine into today/future, reactivate it
        if (routine.getEndDate() != null && today.isAfter(routine.getEndDate())) {
            routine.setStatus("COMPLETED");
        } else if ("COMPLETED".equals(routine.getStatus())) {
            routine.setStatus("ACTIVE");
            routine.setEndWarningNotified(false);
        }

        // Reset end warning flag if end date moved beyond warning window
        if (routine.getEndDate() == null || ChronoUnit.DAYS.between(today, routine.getEndDate()) > endWarningDays) {
            routine.setEndWarningNotified(false);
        }

        DailyRoutine saved = routineRepository.save(routine);
        String todayStatus = executionRepository.findByRoutineIdAndScheduledDate(saved.getId(), today)
                .map(DailyRoutineExecution::getStatus)
                .orElse(null);
        return toResponse(saved, today, todayStatus);
    }

    @Transactional
    public DailyRoutineResponse pauseRoutine(String email, Long id) {
        User user = requireUser(email);
        DailyRoutine routine = requireOwnedRoutine(id, user.getId());
        if ("COMPLETED".equals(routine.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Completed routines cannot be paused");
        }
        routine.setStatus("PAUSED");
        DailyRoutine saved = routineRepository.save(routine);
        LocalDate today = currentDate();
        String todayStatus = executionRepository.findByRoutineIdAndScheduledDate(saved.getId(), today)
                .map(DailyRoutineExecution::getStatus)
                .orElse(null);
        return toResponse(saved, today, todayStatus);
    }

    @Transactional
    public DailyRoutineResponse resumeRoutine(String email, Long id) {
        User user = requireUser(email);
        DailyRoutine routine = requireOwnedRoutine(id, user.getId());
        LocalDate today = currentDate();
        if (routine.getEndDate() != null && today.isAfter(routine.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This routine's end date has passed. Update the end date to resume.");
        }
        routine.setStatus("ACTIVE");
        DailyRoutine saved = routineRepository.save(routine);
        String todayStatus = executionRepository.findByRoutineIdAndScheduledDate(saved.getId(), today)
                .map(DailyRoutineExecution::getStatus)
                .orElse(null);
        return toResponse(saved, today, todayStatus);
    }

    @Transactional
    public DailyRoutineExecutionResponse skipToday(String email, Long id) {
        User user = requireUser(email);
        DailyRoutine routine = requireOwnedRoutine(id, user.getId());
        LocalDate today = currentDate();

        if (!"ACTIVE".equals(routine.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only active routines can be skipped");
        }
        if (!isDueOnDate(routine, today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This routine is not scheduled for today");
        }

        Optional<DailyRoutineExecution> existing = executionRepository.findByRoutineIdAndScheduledDate(routine.getId(), today);
        if (existing.isPresent()) {
            DailyRoutineExecution exec = existing.get();
            if ("LOGGED".equals(exec.getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Today's activity has already been logged for this routine");
            }
            if ("SKIPPED".equals(exec.getStatus())) {
                return toExecutionResponse(exec);
            }
            // Allow skipping a previously failed execution so scheduler does not retry today
            exec.setStatus("SKIPPED");
            exec.setErrorMessage(null);
            exec.setCo2eKg(null);
            return toExecutionResponse(executionRepository.save(exec));
        }

        DailyRoutineExecution skipExec = new DailyRoutineExecution();
        skipExec.setRoutine(routine);
        skipExec.setUser(user);
        skipExec.setScheduledDate(today);
        skipExec.setQuantity(routine.getQuantity());
        skipExec.setUnit(routine.getUnit());
        skipExec.setStatus("SKIPPED");
        return toExecutionResponse(executionRepository.save(skipExec));
    }

    @Transactional
    public void deleteRoutine(String email, Long id) {
        User user = requireUser(email);
        DailyRoutine routine = requireOwnedRoutine(id, user.getId());
        // Execution history cascades; existing activity_logs have ON DELETE SET NULL so all logged activities remain intact.
        routineRepository.delete(routine);
    }

    @Transactional(readOnly = true)
    public DailyRoutineHistoryPageResponse getHistory(String email, String status, Long routineId, int page, int size) {
        User user = requireUser(email);
        if (routineId != null) {
            requireOwnedRoutine(routineId, user.getId());
        }
        String normalizedStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? status.trim().toUpperCase()
                : null;
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        Page<DailyRoutineExecution> result = executionRepository.findHistory(
                user.getId(),
                normalizedStatus,
                routineId,
                PageRequest.of(safePage, safeSize)
        );
        List<DailyRoutineExecutionResponse> items = result.getContent().stream()
                .map(this::toExecutionResponse)
                .toList();
        return new DailyRoutineHistoryPageResponse(
                items,
                result.getTotalElements(),
                result.getTotalPages(),
                result.getNumber(),
                result.getSize()
        );
    }

    // =========================================================================
    // SPRING SCHEDULER — AUTOMATIC DAILY EXECUTION (NO BACKFILL, NO DUPLICATES)
    // =========================================================================

    @EventListener(ApplicationReadyEvent.class)
    public void processOnStartup() {
        if (!runOnStartup) {
            return;
        }
        try {
            processDueRoutines();
        } catch (Exception ex) {
            log.warn("Startup daily routine check failed safely: {}", ex.getMessage());
        }
    }

    @Scheduled(cron = "${carbon.routines.cron:0 */5 * * * ?}")
    public int processDueRoutines() {
        ZoneId zoneId = resolveZoneId();
        ZonedDateTime now = ZonedDateTime.now(zoneId);
        return processDueRoutines(now.toLocalDate(), now.toLocalTime());
    }

    /**
     * Evaluates ONLY the specified calendar date (no future generation, no historical backfill).
     * Duplicate generation for (routine_id, scheduled_date) is blocked by a database unique constraint.
     */
    public int processDueRoutines(LocalDate today, LocalTime currentTime) {
        if (!schedulerRunning.compareAndSet(false, true)) {
            log.debug("Skipped overlapping daily routine scheduler run.");
            return 0;
        }
        int loggedCount = 0;
        try {
            // 1. Mark active routines past their inclusive end date as COMPLETED
            markCompletedRoutines(today);

            // 2. Find all ACTIVE routines eligible for today (startDate <= today <= endDate)
            List<DailyRoutine> candidates = routineRepository.findActiveRoutinesForDate(today);
            for (DailyRoutine routine : candidates) {
                try {
                    // Check ending-soon notification once when within N days of endDate
                    checkAndNotifyEndingSoon(routine, today);

                    if (!routine.isAutoLogEnabled()) {
                        continue;
                    }
                    if (!isDueOnDate(routine, today)) {
                        continue;
                    }
                    if (routine.getLoggingTime() != null && currentTime.isBefore(routine.getLoggingTime())) {
                        continue;
                    }
                    if (executeRoutineForDate(routine.getId(), today)) {
                        loggedCount++;
                    }
                } catch (Exception ex) {
                    log.error("Unexpected error processing routine {}: {}", routine.getId(), ex.getMessage(), ex);
                }
            }
            if (loggedCount > 0) {
                log.info("Daily routine scheduler logged {} activity record(s) for {}.", loggedCount, today);
            }
            return loggedCount;
        } finally {
            schedulerRunning.set(false);
        }
    }

    private void markCompletedRoutines(LocalDate today) {
        requiresNewTemplate.executeWithoutResult(status -> {
            List<DailyRoutine> expired = routineRepository.findActiveRoutinesPastEndDate(today);
            for (DailyRoutine routine : expired) {
                routine.setStatus("COMPLETED");
            }
            if (!expired.isEmpty()) {
                routineRepository.saveAll(expired);
                log.info("Marked {} daily routine(s) as COMPLETED (past end date {}).", expired.size(), today);
            }
        });
    }

    private void checkAndNotifyEndingSoon(DailyRoutine routine, LocalDate today) {
        if (routine.getEndDate() == null || routine.isEndWarningNotified()) {
            return;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, routine.getEndDate());
        if (daysLeft >= 0 && daysLeft <= endWarningDays) {
            requiresNewTemplate.executeWithoutResult(status -> {
                routineRepository.findById(routine.getId()).ifPresent(r -> {
                    if (r.isEndWarningNotified()) return;
                    r.setEndWarningNotified(true);
                    routineRepository.save(r);
                    String dayMsg = daysLeft == 0
                            ? "today (" + r.getEndDate() + ")"
                            : "in " + daysLeft + " day" + (daysLeft == 1 ? "" : "s") + " (" + r.getEndDate() + ")";
                    notifyInApp(
                            r.getUser(),
                            "ROUTINE_ENDING_SOON",
                            "Daily Routine Ending Soon",
                            "Your routine \"" + r.getRoutineName() + "\" ends " + dayMsg + ". Extend its end date to keep auto-logging.",
                            "routines.notifications.endingSoon",
                            Map.of("routineName", r.getRoutineName(), "daysLeft", daysLeft, "endDate", r.getEndDate().toString()),
                            r.getId(),
                            "routine_ending_" + r.getId() + "_" + r.getEndDate()
                    );
                });
            });
        }
    }

    /**
     * Generates at most ONE activity record per (routineId, scheduledDate).
     * Reuses ActivityService.create so emission factors, badges, goals, caches, and analytics stay 100% consistent.
     */
    boolean executeRoutineForDate(Long routineId, LocalDate scheduledDate) {
        Optional<DailyRoutineExecution> existingOpt = executionRepository.findByRoutineIdAndScheduledDate(routineId, scheduledDate);
        if (existingOpt.isPresent()) {
            String existingStatus = existingOpt.get().getStatus();
            // Never re-run LOGGED or SKIPPED dates
            if ("LOGGED".equals(existingStatus) || "SKIPPED".equals(existingStatus)) {
                return false;
            }
        }

        try {
            Boolean created = requiresNewTemplate.execute(txStatus -> {
                DailyRoutine routine = routineRepository.findById(routineId).orElse(null);
                if (routine == null || !"ACTIVE".equals(routine.getStatus()) || !routine.isAutoLogEnabled()) {
                    return false;
                }
                if (!isDueOnDate(routine, scheduledDate)) {
                    return false;
                }

                DailyRoutineExecution execution = executionRepository
                        .findByRoutineIdAndScheduledDate(routineId, scheduledDate)
                        .orElse(null);
                if (execution != null && ("LOGGED".equals(execution.getStatus()) || "SKIPPED".equals(execution.getStatus()))) {
                    return false;
                }

                // Reuse the exact existing activity creation & emission calculation pipeline
                ActivityRequest activityRequest = new ActivityRequest(
                        null,
                        routine.getCategory(),
                        routine.getActivityType(),
                        routine.getQuantity(),
                        routine.getUnit(),
                        scheduledDate
                );
                ActivityResponse savedActivity = activityService.create(routine.getUser().getEmail(), activityRequest);

                ActivityLog activityRef = activityLogRepository.getReferenceById(savedActivity.id());

                if (execution == null) {
                    execution = new DailyRoutineExecution();
                    execution.setRoutine(routine);
                    execution.setUser(routine.getUser());
                    execution.setScheduledDate(scheduledDate);
                }
                execution.setActivityLog(activityRef);
                execution.setQuantity(routine.getQuantity());
                execution.setUnit(routine.getUnit());
                execution.setCo2eKg(savedActivity.co2eKg());
                execution.setStatus("LOGGED");
                execution.setErrorMessage(null);
                executionRepository.saveAndFlush(execution);

                routine.setLastGeneratedDate(scheduledDate);
                routineRepository.save(routine);

                notifyInApp(
                        routine.getUser(),
                        "ROUTINE_ACTIVITY_LOGGED",
                        "Routine Activity Logged",
                        "\"" + routine.getRoutineName() + "\" was automatically logged for " + scheduledDate
                                + " (" + savedActivity.co2eKg().stripTrailingZeros().toPlainString() + " kg CO₂e).",
                        "routines.notifications.autoLogged",
                        Map.of(
                                "routineName", routine.getRoutineName(),
                                "date", scheduledDate.toString(),
                                "co2eKg", savedActivity.co2eKg().stripTrailingZeros().toPlainString()
                        ),
                        savedActivity.id(),
                        "routine_logged_" + routine.getId() + "_" + scheduledDate
                );
                return true;
            });
            return Boolean.TRUE.equals(created);
        } catch (DataIntegrityViolationException dup) {
            log.debug("Prevented duplicate routine execution for routine {} on {}", routineId, scheduledDate);
            return false;
        } catch (Exception ex) {
            recordFailure(routineId, scheduledDate, ex.getMessage());
            return false;
        }
    }

    private void recordFailure(Long routineId, LocalDate scheduledDate, String rawError) {
        String safeError = (rawError != null && !rawError.isBlank())
                ? (rawError.length() > 480 ? rawError.substring(0, 480) : rawError)
                : "Failed to generate scheduled activity (emission factor unavailable or invalid).";

        try {
            requiresNewTemplate.executeWithoutResult(status -> {
                DailyRoutine routine = routineRepository.findById(routineId).orElse(null);
                if (routine == null) return;

                DailyRoutineExecution existing = executionRepository
                        .findByRoutineIdAndScheduledDate(routineId, scheduledDate)
                        .orElse(null);
                if (existing != null && ("LOGGED".equals(existing.getStatus()) || "SKIPPED".equals(existing.getStatus()))) {
                    return;
                }
                boolean firstFailureNotice = (existing == null);
                DailyRoutineExecution execution = existing != null ? existing : new DailyRoutineExecution();
                execution.setRoutine(routine);
                execution.setUser(routine.getUser());
                execution.setScheduledDate(scheduledDate);
                execution.setQuantity(routine.getQuantity());
                execution.setUnit(routine.getUnit());
                execution.setStatus("FAILED");
                execution.setErrorMessage(safeError);
                executionRepository.saveAndFlush(execution);

                if (firstFailureNotice) {
                    notifyInApp(
                            routine.getUser(),
                            "ROUTINE_LOGGING_FAILED",
                            "Routine Logging Failed",
                            "Could not auto-log \"" + routine.getRoutineName() + "\" for " + scheduledDate + ": " + safeError,
                            "routines.notifications.failed",
                            Map.of(
                                    "routineName", routine.getRoutineName(),
                                    "date", scheduledDate.toString(),
                                    "reason", safeError
                            ),
                            routine.getId(),
                            "routine_failed_" + routine.getId() + "_" + scheduledDate
                    );
                }
            });
            log.warn("Recorded FAILED execution for routine {} on {}: {}", routineId, scheduledDate, safeError);
        } catch (Exception nested) {
            log.error("Failed to record execution failure for routine {}: {}", routineId, nested.getMessage());
        }
    }

    // =========================================================================
    // SCHEDULE & HELPER LOGIC
    // =========================================================================

    public boolean isDueOnDate(DailyRoutine routine, LocalDate date) {
        if (routine == null || date == null) return false;
        if (date.isBefore(routine.getStartDate())) return false;
        if (routine.getEndDate() != null && date.isAfter(routine.getEndDate())) return false;

        Set<DayOfWeek> days = parseDaysOfWeek(routine.getRepeatFrequency(), routine.getDaysOfWeek());
        return days.contains(date.getDayOfWeek());
    }

    public LocalDate calculateNextScheduledDate(DailyRoutine routine, LocalDate today, String todayStatus) {
        if (!"ACTIVE".equals(routine.getStatus()) || !routine.isAutoLogEnabled()) {
            return null;
        }
        LocalDate cursor = today.isBefore(routine.getStartDate()) ? routine.getStartDate() : today;
        if (cursor.equals(today) && ("LOGGED".equals(todayStatus) || "SKIPPED".equals(todayStatus))) {
            cursor = cursor.plusDays(1);
        }
        if (routine.getEndDate() != null && cursor.isAfter(routine.getEndDate())) {
            return null;
        }
        Set<DayOfWeek> days = parseDaysOfWeek(routine.getRepeatFrequency(), routine.getDaysOfWeek());
        if (days.isEmpty()) return null;

        for (int i = 0; i < 366; i++) {
            LocalDate candidate = cursor.plusDays(i);
            if (routine.getEndDate() != null && candidate.isAfter(routine.getEndDate())) {
                return null;
            }
            if (days.contains(candidate.getDayOfWeek())) {
                return candidate;
            }
        }
        return null;
    }

    private List<DailyRoutineOverviewResponse.UpcomingRoutineItem> buildUpcomingItems(
            List<DailyRoutine> routines,
            LocalDate today,
            Map<Long, String> todayStatusMap
    ) {
        List<DailyRoutineOverviewResponse.UpcomingRoutineItem> items = new ArrayList<>();
        for (DailyRoutine routine : routines) {
            if (!"ACTIVE".equals(routine.getStatus()) || !routine.isAutoLogEnabled()) continue;
            String todayStatus = todayStatusMap.get(routine.getId());
            LocalDate next = calculateNextScheduledDate(routine, today, todayStatus);
            if (next != null && !next.isAfter(today.plusDays(7))) {
                items.add(new DailyRoutineOverviewResponse.UpcomingRoutineItem(
                        routine.getId(),
                        routine.getRoutineName(),
                        routine.getCategory(),
                        routine.getActivityType(),
                        routine.getQuantity(),
                        routine.getUnit(),
                        next,
                        routine.getLoggingTime(),
                        next.equals(today),
                        todayStatus
                ));
            }
        }
        items.sort(Comparator.comparing(DailyRoutineOverviewResponse.UpcomingRoutineItem::scheduledDate)
                .thenComparing(i -> i.loggingTime() != null ? i.loggingTime() : LocalTime.MAX));
        return items;
    }

    private void validateSchedule(DailyRoutineRequest request) {
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date cannot be earlier than start date");
        }
        String freq = normalizeFrequency(request.repeatFrequency());
        if ("WEEKLY".equals(freq) && (request.daysOfWeek() == null || request.daysOfWeek().isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one weekday for a weekly routine");
        }
    }

    private void ensureActiveFactorExists(String category, String activityType, String unit) {
        boolean exists = emissionFactorRepository
                .findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                        category.trim(), activityType.trim(), unit.trim())
                .isPresent();
        if (!exists) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No active emission factor matches the selected category, activity type, and unit");
        }
    }

    private String normalizeFrequency(String raw) {
        String upper = raw == null ? "WEEKLY" : raw.trim().toUpperCase();
        if (!"DAILY".equals(upper) && !"WEEKLY".equals(upper)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Repeat frequency must be DAILY or WEEKLY");
        }
        return upper;
    }

    private String formatDaysOfWeek(String frequency, List<String> rawDays) {
        if ("DAILY".equals(frequency)) {
            return ALL_DAYS.stream().map(DayOfWeek::name).collect(Collectors.joining(","));
        }
        Set<DayOfWeek> parsed = new LinkedHashSet<>();
        for (String day : rawDays) {
            if (day == null || day.isBlank()) continue;
            try {
                parsed.add(DayOfWeek.valueOf(day.trim().toUpperCase()));
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid weekday: " + day);
            }
        }
        if (parsed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one weekday");
        }
        return ALL_DAYS.stream()
                .filter(parsed::contains)
                .map(DayOfWeek::name)
                .collect(Collectors.joining(","));
    }

    private Set<DayOfWeek> parseDaysOfWeek(String frequency, String csv) {
        if ("DAILY".equalsIgnoreCase(frequency)) {
            return new LinkedHashSet<>(ALL_DAYS);
        }
        Set<DayOfWeek> set = new LinkedHashSet<>();
        if (csv != null && !csv.isBlank()) {
            for (String token : csv.split(",")) {
                try {
                    set.add(DayOfWeek.valueOf(token.trim().toUpperCase()));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return set;
    }

    private DailyRoutineResponse toResponse(DailyRoutine r, LocalDate today, String todayStatus) {
        List<String> days = parseDaysOfWeek(r.getRepeatFrequency(), r.getDaysOfWeek()).stream()
                .map(DayOfWeek::name)
                .toList();
        boolean scheduledToday = "ACTIVE".equals(r.getStatus()) && isDueOnDate(r, today);
        LocalDate next = calculateNextScheduledDate(r, today, todayStatus);
        return new DailyRoutineResponse(
                r.getId(),
                r.getRoutineName(),
                r.getCategory(),
                r.getActivityType(),
                r.getQuantity(),
                r.getUnit(),
                r.getRepeatFrequency(),
                days,
                r.getStartDate(),
                r.getEndDate(),
                r.getLoggingTime(),
                r.isAutoLogEnabled(),
                r.getStatus(),
                r.getLastGeneratedDate(),
                next,
                scheduledToday,
                todayStatus,
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private DailyRoutineExecutionResponse toExecutionResponse(DailyRoutineExecution e) {
        return new DailyRoutineExecutionResponse(
                e.getId(),
                e.getRoutine().getId(),
                e.getRoutine().getRoutineName(),
                e.getRoutine().getCategory(),
                e.getRoutine().getActivityType(),
                e.getActivityLog() != null ? e.getActivityLog().getId() : null,
                e.getScheduledDate(),
                e.getQuantity(),
                e.getUnit(),
                e.getCo2eKg(),
                e.getStatus(),
                e.getErrorMessage(),
                e.getExecutedAt()
        );
    }

    private void notifyInApp(
            User user,
            String notificationType,
            String title,
            String message,
            String translationKey,
            Map<String, Object> translationParams,
            Long referenceId,
            String eventKey
    ) {
        if (notificationService == null || user == null) return;
        notificationService.notifyUser(
                user,
                null,
                "ACTIVITY",
                notificationType,
                title,
                message,
                translationKey,
                translationParams,
                "DAILY_ROUTINE",
                referenceId,
                "/routines",
                eventKey
        );
    }

    private User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private DailyRoutine requireOwnedRoutine(Long id, Long userId) {
        return routineRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Daily routine not found"));
    }

    private LocalDate currentDate() {
        return LocalDate.now(resolveZoneId());
    }

    private ZoneId resolveZoneId() {
        try {
            return ZoneId.of(configuredTimezone);
        } catch (Exception ex) {
            return ZoneOffset.UTC;
        }
    }
}
