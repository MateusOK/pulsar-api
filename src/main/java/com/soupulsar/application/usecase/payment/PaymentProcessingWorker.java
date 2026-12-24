package com.soupulsar.application.usecase.payment;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.soupulsar.domain.repository.PaymentRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentProcessingWorker {
    private final PaymentProcessingJobService jobs;
    private final ProcessPaymentUseCase processPaymentUseCase;
    private final PaymentRepository paymentRepository;
    private final com.soupulsar.application.booking.BookingExpirationService bookingExpirationService;

    @Scheduled(fixedDelayString = "${app.scheduling.payment-processing-delay-ms:1000}")
    public void processNext() {
        jobs.claim().ifPresent(job -> {
            var token = job.getLeaseToken();
            log.info("Payment processing job started: jobId={}, paymentId={}, attempt={}",
                    job.getId(), job.getPaymentId(), job.getAttempts());
            try {
                processPaymentUseCase.execute(job.getPaymentId());
                jobs.complete(job.getId(), token);
            } catch (RuntimeException error) {
                log.warn("Payment processing job failed: jobId={}, paymentId={}, attempt={}, exceptionType={}",
                        job.getId(), job.getPaymentId(), job.getAttempts(), error.getClass().getSimpleName());
                var payment = paymentRepository.findById(job.getPaymentId()).orElse(null);
                if (payment != null && (payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.FAILED
                        || payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.CANCELLED)) {
                    if (payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.FAILED) {
                        bookingExpirationService.cancelAfterDefinitivePaymentFailure(job.getPaymentId());
                    }
                    boolean transitionAccepted = jobs.fail(job.getId(), token, error.getMessage());
                    log.warn("Payment processing job failure transition attempted: jobId={}, paymentId={}, paymentStatus={}, attempt={}, transitionAccepted={}",
                            job.getId(), job.getPaymentId(), payment.getPaymentStatus(), job.getAttempts(), transitionAccepted);
                } else if (payment != null && (payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.PAID
                        || payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.REFUND_PENDING
                        || payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.REFUNDED)) {
                    boolean transitionAccepted = jobs.complete(job.getId(), token);
                    log.info("Payment processing job completion transition attempted from terminal payment state: jobId={}, paymentId={}, paymentStatus={}, transitionAccepted={}",
                            job.getId(), job.getPaymentId(), payment.getPaymentStatus(), transitionAccepted);
                } else {
                    boolean transitionAccepted = jobs.retry(job.getId(), token, error.getMessage());
                    log.warn("Payment processing job retry transition attempted: jobId={}, paymentId={}, paymentStatus={}, attempt={}, transitionAccepted={}",
                            job.getId(), job.getPaymentId(), payment == null ? "NOT_FOUND" : payment.getPaymentStatus(),
                            job.getAttempts(), transitionAccepted);
                }
            }
        });
    }
}
