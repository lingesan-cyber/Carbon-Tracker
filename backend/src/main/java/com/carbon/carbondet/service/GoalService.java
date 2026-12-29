package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.GoalBaselineResponse;
import com.carbon.carbondet.dto.GoalRequest;
import com.carbon.carbondet.dto.GoalResponse;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.event.CarbonReductionMilestoneReachedEvent;
import com.carbon.carbondet.event.GoalAchievedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class GoalService {
    private final GoalRepository goalRepository;
    private final UserRepository userRepository;
    private final GoalProgressService goalProgressService;
    private final ApplicationEventPublisher eventPublisher;
    private final BadgeService badgeService;
    private NotificationService notificationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public GoalService(
            GoalRepository goalRepository,
            UserRepository userRepository,
            GoalProgressService goalProgressService) {
        this(goalRepository, userRepository, goalProgressService, null, null);
    }

    @Autowired
    public GoalService(
            GoalRepository goalRepository,
            UserRepository userRepository,
            GoalProgressService goalProgressService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher,
            @Autowired(required = false) BadgeService badgeService) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
        this.goalProgressService = goalProgressService;
        this.eventPublisher = eventPublisher;
        this.badgeService = badgeService;
    }

    @Transactional
    public GoalResponse create(String email, GoalRequest request) {
        User u = user(email);
        validateDates(request);

        Goal goal = new Goal();
        goal.setUser(u);
        apply(goal, request, u);

        Goal saved = goalRepository.save(goal);
        if (notificationService != null) {
            notificationService.notifyUser(
                    u,
                    saved,
                    "GOALS",
                    "GOAL_CREATED",
                    "Goal Created: " + saved.getTitle(),
                    "Your sustainability goal \"" + saved.getTitle() + "\" (-" + saved.getTargetReductionPercentage() + "%) is now active.",
                    "notificationsModule.events.goalCreated",
                    java.util.Map.of("title", saved.getTitle(), "reduction", saved.getTargetReductionPercentage()),
                    "GOAL",
                    saved.getId(),
                    "/goals",
                    "goal_created_" + saved.getId()
            );
        }
        goalProgressService.recalculateGoalProgress(saved);
        return GoalResponse.from(saved);
    }

    public List<GoalResponse> findAll(String email) {
        User u = user(email);
        try {
            goalProgressService.recalculateAllForUser(u.getId());
        } catch (Exception e) {
            // Keep going even if recalculation has non-critical issue
        }
        return goalRepository.findAllByUserIdOrderByStartDateDesc(u.getId())
                .stream()
                .map(GoalResponse::from)
                .toList();
    }

    @Transactional
    public GoalResponse update(String email, Long id, GoalRequest request) {
        validateDates(request);
        Goal goal = goal(id, email);
        applyUpdate(goal, request);
        Goal saved = goalRepository.save(goal);
        goalProgressService.recalculateGoalProgress(saved);
        return GoalResponse.from(saved);
    }

    @Transactional
    public GoalResponse updateStatus(String email, Long id, GoalStatus status) {
        Goal goal = goal(id, email);
        GoalStatus previousStatus = goal.getStatus();
        goal.setStatus(status);
        if (status == GoalStatus.COMPLETED) {
            boolean transitionedToCompleted = previousStatus != GoalStatus.COMPLETED;
            if (transitionedToCompleted && goal.getCompletedAt() == null) {
                goal.setCompletedAt(java.time.OffsetDateTime.now());
            }
            goal.setPredictionStatus("ACHIEVED");
            if (transitionedToCompleted && eventPublisher != null) {
                BigDecimal savedReduction = BigDecimal.ZERO;
                if (goal.getBaselineEmissions() != null && goal.getCurrentEmissions() != null
                        && Boolean.TRUE.equals(goal.getHasActivityData())) {
                    savedReduction = goal.getBaselineEmissions().subtract(goal.getCurrentEmissions()).max(BigDecimal.ZERO);
                }
                eventPublisher.publishEvent(new GoalAchievedEvent(goal.getUser().getId(), goal.getId(), savedReduction));

                if (badgeService != null) {
                    BigDecimal cumulative = badgeService.calculateVerifiedReductionKg(goal.getUser().getId());
                    eventPublisher.publishEvent(new CarbonReductionMilestoneReachedEvent(goal.getUser().getId(), cumulative));
                }
            }
        } else if (status == GoalStatus.ACTIVE && "ACHIEVED".equals(goal.getPredictionStatus())) {
            goal.setPredictionStatus("ON_TRACK");
        }
        Goal saved = goalRepository.save(goal);
        return GoalResponse.from(saved);
    }

    @Transactional
    public GoalResponse pause(String email, Long id) {
        return updateStatus(email, id, GoalStatus.PAUSED);
    }

    @Transactional
    public GoalResponse resume(String email, Long id) {
        return updateStatus(email, id, GoalStatus.ACTIVE);
    }

    @Transactional
    public GoalResponse markCelebrationSeen(String email, Long id) {
        Goal goal = goal(id, email);
        goal.setCelebrationShown(true);
        Goal saved = goalRepository.save(goal);
        return GoalResponse.from(saved);
    }

    public void delete(String email, Long id) {
        goalRepository.delete(goal(id, email));
    }

    private void apply(Goal goal, GoalRequest request, User u) {
        goal.setTitle(request.title());
        goal.setDescription(request.description());
        goal.setCategory(request.category());

        LocalDate startDate = request.startDate() != null ? request.startDate() : LocalDate.now();
        goal.setStartDate(startDate);
        if (goal.getStartedAt() == null) {
            goal.setStartedAt(OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS));
        }

        int duration = request.durationDays() != null && request.durationDays() > 0 ? request.durationDays() : 30;
        goal.setDurationDays(duration);

        LocalDate endDate = request.endDate() != null ? request.endDate() : startDate.plusDays(duration);
        goal.setEndDate(endDate);

        goal.setUnit(request.unit() != null ? request.unit() : "kg CO2e");

        // Baseline calculation / resolution (with optional category filtering)
        BigDecimal baseline = request.baselineEmissions();
        if (baseline == null || baseline.compareTo(BigDecimal.ZERO) <= 0) {
            GoalBaselineResponse blResp = goalProgressService.calculateBaseline(u.getId(), startDate, request.category());
            baseline = blResp.baselineEmissions();
        }
        goal.setBaselineEmissions(baseline);

        // Target reduction percentage resolution
        BigDecimal targetReduction = request.targetReductionPercentage();
        if (targetReduction == null && request.targetValue() != null && baseline.compareTo(BigDecimal.ZERO) > 0) {
            targetReduction = baseline.subtract(request.targetValue())
                    .multiply(BigDecimal.valueOf(100))
                    .divide(baseline, 1, RoundingMode.HALF_UP)
                    .max(BigDecimal.valueOf(5.0));
        } else if (targetReduction == null) {
            targetReduction = BigDecimal.valueOf(20.0);
        }
        goal.setTargetReductionPercentage(targetReduction);

        // Automatically calculate Target Emissions = Baseline * (1 - Target Reduction / 100)
        BigDecimal targetEmissions = baseline.multiply(BigDecimal.ONE.subtract(targetReduction.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)))
                .setScale(2, RoundingMode.HALF_UP);
        goal.setTargetEmissions(targetEmissions);
        goal.setTargetValue(targetEmissions);

        BigDecimal current = request.currentValue() != null ? request.currentValue() : BigDecimal.ZERO;
        goal.setCurrentValue(current);
        goal.setCurrentEmissions(current);

        if (goal.getStatus() == null) {
            goal.setStatus(GoalStatus.ACTIVE);
        }
        goal.setPredictionStatus("INSUFFICIENT_DATA");
    }

    private void applyUpdate(Goal goal, GoalRequest request) {
        goal.setTitle(request.title());
        goal.setDescription(request.description());
        if (request.category() != null) {
            goal.setCategory(request.category());
        }

        if (request.durationDays() != null && request.durationDays() > 0) {
            goal.setDurationDays(request.durationDays());
        }

        if (request.endDate() != null) {
            goal.setEndDate(request.endDate());
            if (goal.getStartDate() != null && (request.durationDays() == null || request.durationDays() <= 0)) {
                goal.setDurationDays((int) Math.max(1, ChronoUnit.DAYS.between(goal.getStartDate(), request.endDate())));
            }
        }

        if (request.baselineEmissions() != null && request.baselineEmissions().compareTo(BigDecimal.ZERO) > 0) {
            goal.setBaselineEmissions(request.baselineEmissions());
        }

        if (request.targetReductionPercentage() != null) {
            goal.setTargetReductionPercentage(request.targetReductionPercentage());
            BigDecimal baseline = goal.getBaselineEmissions() != null ? goal.getBaselineEmissions() : BigDecimal.valueOf(100);
            BigDecimal targetEmissions = baseline.multiply(BigDecimal.ONE.subtract(request.targetReductionPercentage().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)))
                    .setScale(2, RoundingMode.HALF_UP);
            goal.setTargetEmissions(targetEmissions);
            goal.setTargetValue(targetEmissions);
        }
    }

    private void validateDates(GoalRequest request) {
        if (request.startDate() != null && request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "endDate must not be before startDate");
        }
    }

    private Goal goal(Long id, String email) {
        return goalRepository.findByIdAndUserId(id, user(email).getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Goal not found"));
    }

    public User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }
}
