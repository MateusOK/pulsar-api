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
            try {
                processPaymentUseCase.execute(job.getPaymentId());
                jobs.complete(job.getId(), token);
            } catch (RuntimeException error) {
                log.warn("Payment job {} failed; it will be reconciled and retried", job.getId(), error);
                var payment = paymentRepository.findById(job.getPaymentId()).orElse(null);
                if (payment != null && (payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.FAILED
                        || payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.CANCELLED)) {
                    if (payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.FAILED) {
                        bookingExpirationService.cancelAfterDefinitivePaymentFailure(job.getPaymentId());
                    }
                    jobs.fail(job.getId(), token, error.getMessage());
                } else if (payment != null && (payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.PAID
                        || payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.REFUND_PENDING
                        || payment.getPaymentStatus() == com.soupulsar.domain.model.enums.PaymentStatus.REFUNDED)) {
                    jobs.complete(job.getId(), token);
                } else {
                    jobs.retry(job.getId(), token, error.getMessage());
                }
            }
        });
    }
}
