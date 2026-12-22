package com.soupulsar.api.controllers;

import com.soupulsar.application.usecase.payment.PaymentProcessingManualReviewRequest;
import com.soupulsar.application.usecase.payment.PaymentProcessingManualReviewResolutionResponse;
import com.soupulsar.application.usecase.payment.PaymentProcessingManualReviewResponse;
import com.soupulsar.application.usecase.payment.PaymentProcessingManualReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/payment-processing-jobs/manual-review")
@RequiredArgsConstructor
public class PaymentProcessingAdminController {
    private final PaymentProcessingManualReviewService manualReviewService;

    @GetMapping
    public List<PaymentProcessingManualReviewResponse> list() {
        return manualReviewService.list();
    }

    @PostMapping("/{jobId}/resolve")
    public PaymentProcessingManualReviewResolutionResponse resolve(
            @PathVariable UUID jobId,
            @RequestBody @Valid PaymentProcessingManualReviewRequest request) {
        return manualReviewService.resolve(jobId, request);
    }
}
