package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ActivityRequest;
import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.EmissionFactor;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.EmissionFactorRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.event.ActivityLoggedEvent;
import com.carbon.carbondet.event.StreakMilestoneReachedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
public class ActivityService {
    private final ActivityLogRepository activityRepository;
    private final EmissionFactorRepository factorRepository;
    private final UserRepository userRepository;
    private final BadgeService badgeService;
    private final CacheInvalidationService cacheInvalidationService;
    private final ApplicationEventPublisher eventPublisher;
    private final GoalProgressService goalProgressService;
    private NotificationService notificationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public ActivityService(ActivityLogRepository activityRepository, EmissionFactorRepository factorRepository,
                           UserRepository userRepository, BadgeService badgeService) {
        this(activityRepository, factorRepository, userRepository, badgeService, null, null, null);
    }

    public ActivityService(ActivityLogRepository activityRepository, EmissionFactorRepository factorRepository,
                           UserRepository userRepository, BadgeService badgeService,
                           CacheInvalidationService cacheInvalidationService) {
        this(activityRepository, factorRepository, userRepository, badgeService, cacheInvalidationService, null, null);
    }

    public ActivityService(ActivityLogRepository activityRepository, EmissionFactorRepository factorRepository,
                           UserRepository userRepository, BadgeService badgeService,
                           CacheInvalidationService cacheInvalidationService,
                           ApplicationEventPublisher eventPublisher) {
        this(activityRepository, factorRepository, userRepository, badgeService, cacheInvalidationService, eventPublisher, null);
    }

    @Autowired
    public ActivityService(ActivityLogRepository activityRepository, EmissionFactorRepository factorRepository,
                           UserRepository userRepository, BadgeService badgeService,
                           @Autowired(required = false) CacheInvalidationService cacheInvalidationService,
                           @Autowired(required = false) ApplicationEventPublisher eventPublisher,
                           @Autowired(required = false) GoalProgressService goalProgressService) {
        this.activityRepository = activityRepository;
        this.factorRepository = factorRepository;
        this.userRepository = userRepository;
        this.badgeService = badgeService;
        this.cacheInvalidationService = cacheInvalidationService;
        this.eventPublisher = eventPublisher;
        this.goalProgressService = goalProgressService;
    }

    @Transactional
    public ActivityResponse create(String email, ActivityRequest request) {
        User user = user(email);
        EmissionFactor factor = factor(request);
        ActivityLog activity = new ActivityLog();
        activity.setUser(user);
        apply(activity, request, factor);
        ActivityLog savedActivity = activityRepository.save(activity);
        ActivityResponse response = ActivityResponse.from(savedActivity);
        badgeService.awardEligibleBadges(user);

        if (notificationService != null) {
            long totalLogged = activityRepository.countByUserId(user.getId());
            if (totalLogged == 1 || totalLogged == 10 || totalLogged == 25 || totalLogged == 50 || totalLogged == 100) {
                notificationService.notifyUser(
                        user,
                        null,
                        "ACTIVITY",
                        "ACTIVITY_MILESTONE",
                        totalLogged == 1 ? "First Activity Logged" : totalLogged + " Activities Logged",
                        "You have logged " + totalLogged + " carbon tracking " + (totalLogged == 1 ? "activity." : "activities."),
                        "notificationsModule.events.activityMilestone",
                        java.util.Map.of("count", totalLogged),
                        "ACTIVITY",
                        savedActivity.getId(),
                        "/activities",
                        "activity_milestone_" + user.getId() + "_" + totalLogged
                );
            }
        }

        if (goalProgressService != null) {
            try {
                goalProgressService.recalculateAllForUser(user.getId());
            } catch (Exception ex) {
                // Non-blocking for activity creation
            }
        }

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new ActivityLoggedEvent(
                    user.getId(),
                    savedActivity.getId(),
                    savedActivity.getLogDate(),
                    savedActivity.getCategory(),
                    savedActivity.getCo2eKg()
            ));

            if (!badgeService.hasUserEarnedBadge(user.getId(), "Consistency Pro")) {
                int currentStreak = badgeService.calculateUserCurrentStreak(user.getId());
                if (currentStreak >= 7) {
                    eventPublisher.publishEvent(new StreakMilestoneReachedEvent(user.getId(), currentStreak));
                }
            }
        }

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictUserCaches(user.getId());
        }
        return response;
    }

    public List<ActivityResponse> findAll(String email, LocalDate from, LocalDate to, String category) {
        Long userId = user(email).getId();
        List<ActivityLog> activities;
        if (from != null && to != null && category != null) {
            activities = activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, category, from, to);
        } else if (from != null && to != null) {
            activities = activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, from, to);
        } else if (category != null) {
            activities = activityRepository.findAllByUserIdAndCategoryIgnoreCaseOrderByLogDateDescCreatedAtDesc(userId, category);
        } else {
            activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(userId);
        }
        return activities.stream().map(ActivityResponse::from).toList();
    }

    public ActivityResponse findOne(String email, Long id) {
        return ActivityResponse.from(activityRepository.findByIdAndUserId(id, user(email).getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found")));
    }

    @Transactional
    public ActivityResponse update(String email, Long id, ActivityRequest request) {
        ActivityLog activity = activityRepository.findByIdAndUserId(id, user(email).getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found"));
        EmissionFactor factor = factor(request);
        apply(activity, request, factor);
        ActivityResponse response = ActivityResponse.from(activityRepository.save(activity));
        badgeService.awardEligibleBadges(activity.getUser());
        if (goalProgressService != null) {
            try {
                goalProgressService.recalculateAllForUser(activity.getUser().getId());
            } catch (Exception ex) {
                // Non-blocking for activity update
            }
        }
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictUserCaches(activity.getUser().getId());
        }
        return response;
    }

    @Transactional
    public void delete(String email, Long id) {
        User user = user(email);
        ActivityLog activity = activityRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found"));
        activityRepository.delete(activity);
        if (goalProgressService != null) {
            try {
                goalProgressService.recalculateAllForUser(user.getId());
            } catch (Exception ex) {
                // Non-blocking for activity deletion
            }
        }
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictUserCaches(user.getId());
        }
    }

    private void apply(ActivityLog activity, ActivityRequest request, EmissionFactor factor) {
        activity.setEmissionFactor(factor);
        activity.setCategory(request.category());
        activity.setActivityType(request.activityType());
        activity.setQuantity(request.quantity());
        activity.setUnit(request.unit());
        activity.setLogDate(request.logDate());
        activity.setEmissionFactorSnapshot(factor.getKgCo2ePerUnit());
        activity.setCo2eKg(request.quantity().multiply(factor.getKgCo2ePerUnit()).setScale(4, RoundingMode.HALF_UP));
    }

    private EmissionFactor factor(ActivityRequest request) {
        if (request.emissionFactorId() != null) {
            return factorRepository.findById(request.emissionFactorId())
                    .filter(f -> Boolean.TRUE.equals(f.getIsActive()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active emission factor not found"));
        }
        return factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                        request.category(), request.activityType(), request.unit())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No active emission factor matches category, activity type, and unit"));
    }

    private User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }
}
