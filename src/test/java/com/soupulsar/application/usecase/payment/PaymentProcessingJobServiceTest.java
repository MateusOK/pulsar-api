package com.soupulsar.application.usecase.payment;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentProcessingJobServiceTest {
    private final PaymentProcessingJobJpaRepository repository = mock(PaymentProcessingJobJpaRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC);
    private final PaymentProcessingJobService service = new PaymentProcessingJobService(repository, clock);

    @Test
    void claimAssignsFreshLeaseAndMarksProcessing() {
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        job.setAttempts(0);
        when(repository.claimNext()).thenReturn(Optional.of(job));

        PaymentProcessingJobEntity claimed = service.claim().orElseThrow();

        assertEquals("PROCESSING", claimed.getStatus());
        assertEquals(1, claimed.getAttempts());
        assertNotNull(claimed.getLeaseToken());
        assertEquals(clock.instant().plusSeconds(180), claimed.getLockedUntil());
    }

    @Test
    void staleLeaseCannotCompleteOrScheduleRetry() {
        UUID actualToken = UUID.randomUUID();
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        job.setLeaseToken(actualToken);
        when(repository.findByIdForUpdate(any())).thenReturn(Optional.of(job));

        assertFalse(service.complete(UUID.randomUUID(), UUID.randomUUID()));
        assertFalse(service.retry(UUID.randomUUID(), UUID.randomUUID(), "late result"));
        assertNull(job.getStatus());
    }

    @Test
    void transitionsRepeatedUnknownJobToManualReviewAtConfiguredAttemptLimit() {
        ReflectionTestUtils.setField(service, "manualReviewAfterAttempts", 2);
        UUID token = UUID.randomUUID();
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        job.setId(UUID.randomUUID());
        job.setStatus("PROCESSING");
        job.setAttempts(2);
        job.setLeaseToken(token);
        when(repository.findByIdForUpdate(job.getId())).thenReturn(Optional.of(job));

        assertTrue(service.retry(job.getId(), token, "Asaas result remains unknown"));

        assertEquals("MANUAL_REVIEW", job.getStatus());
        assertNull(job.getLeaseToken());
        assertEquals("Asaas result remains unknown", job.getLastError());
    }
}
