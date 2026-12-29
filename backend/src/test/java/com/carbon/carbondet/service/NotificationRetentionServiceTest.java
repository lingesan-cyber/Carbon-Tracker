package com.carbon.carbondet.service;

import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationRetentionServiceTest {

    @Mock
    private GoalNotificationRepository notificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        notificationService = new NotificationService(
                notificationRepository,
                userRepository,
                organizationRepository,
                new ObjectMapper(),
                transactionManager
        );
    }

    @Test
    void cleanupExpiredNotifications_usesExactSevenDayUtcCutoffAndReturnsDeletedCount() {
        OffsetDateTime referenceNow = OffsetDateTime.of(2026, 12, 26, 2, 30, 0, 0, ZoneOffset.UTC);
        when(notificationRepository.deleteByCreatedAtBefore(any(OffsetDateTime.class))).thenReturn(5);

        int deleted = notificationService.cleanupExpiredNotifications(referenceNow);

        assertThat(deleted).isEqualTo(5);
        ArgumentCaptor<OffsetDateTime> cutoffCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(notificationRepository, times(1)).deleteByCreatedAtBefore(cutoffCaptor.capture());

        OffsetDateTime expectedCutoff = OffsetDateTime.of(2026, 12, 19, 2, 30, 0, 0, ZoneOffset.UTC);
        assertThat(cutoffCaptor.getValue()).isEqualTo(expectedCutoff);
        assertThat(cutoffCaptor.getValue().getOffset()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void cleanupExpiredNotifications_convertsNonUtcReferenceTimestampToUtcCutoff() {
        // 2026-12-26T08:00+05:30 == 2026-12-26T02:30Z
        OffsetDateTime istNow = OffsetDateTime.of(2026, 12, 26, 8, 0, 0, 0, ZoneOffset.ofHoursMinutes(5, 30));
        when(notificationRepository.deleteByCreatedAtBefore(any(OffsetDateTime.class))).thenReturn(2);

        notificationService.cleanupExpiredNotifications(istNow);

        ArgumentCaptor<OffsetDateTime> cutoffCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(notificationRepository).deleteByCreatedAtBefore(cutoffCaptor.capture());
        assertThat(cutoffCaptor.getValue()).isEqualTo(OffsetDateTime.of(2026, 12, 19, 2, 30, 0, 0, ZoneOffset.UTC));
    }

    @Test
    void cleanupExpiredNotifications_emptyTable_returnsZeroSafely() {
        when(notificationRepository.deleteByCreatedAtBefore(any(OffsetDateTime.class))).thenReturn(0);

        int deleted = notificationService.cleanupExpiredNotifications(OffsetDateTime.now(ZoneOffset.UTC));

        assertThat(deleted).isEqualTo(0);
    }

    @Test
    void cleanupExpiredNotifications_clampsInvalidRetentionDaysToMinimumOneDay() {
        ReflectionTestUtils.setField(notificationService, "retentionDays", 0);
        OffsetDateTime referenceNow = OffsetDateTime.of(2026, 12, 26, 2, 30, 0, 0, ZoneOffset.UTC);
        when(notificationRepository.deleteByCreatedAtBefore(any(OffsetDateTime.class))).thenReturn(1);

        notificationService.cleanupExpiredNotifications(referenceNow);

        ArgumentCaptor<OffsetDateTime> cutoffCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(notificationRepository).deleteByCreatedAtBefore(cutoffCaptor.capture());
        assertThat(cutoffCaptor.getValue()).isEqualTo(referenceNow.minusDays(1));
    }

    @Test
    void cleanupExpiredNotifications_whenPreviousRunActive_skipsDuplicateExecution() {
        AtomicBoolean flag = (AtomicBoolean) ReflectionTestUtils.getField(notificationService, "cleanupRunning");
        assertThat(flag).isNotNull();
        flag.set(true);

        int deleted = notificationService.cleanupExpiredNotifications(OffsetDateTime.now(ZoneOffset.UTC));

        assertThat(deleted).isEqualTo(0);
        verify(notificationRepository, never()).deleteByCreatedAtBefore(any());
        flag.set(false);
    }

    @Test
    void cleanupExpiredNotifications_onRepositoryException_returnsZeroAndReleasesLock() {
        when(notificationRepository.deleteByCreatedAtBefore(any(OffsetDateTime.class)))
                .thenThrow(new RuntimeException("Database unavailable"));

        int deleted = notificationService.cleanupExpiredNotifications(OffsetDateTime.now(ZoneOffset.UTC));

        assertThat(deleted).isEqualTo(0);
        AtomicBoolean flag = (AtomicBoolean) ReflectionTestUtils.getField(notificationService, "cleanupRunning");
        assertThat(flag.get()).isFalse();
    }

    @Test
    void cleanupMethod_isScheduledOnceDailyInUtc() throws Exception {
        Method method = NotificationService.class.getMethod("cleanupExpiredNotifications");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).contains("0 30 2 * * ?");
        assertThat(scheduled.zone()).contains("UTC");
    }
}
