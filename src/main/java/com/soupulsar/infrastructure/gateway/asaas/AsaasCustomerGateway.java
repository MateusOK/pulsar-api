package com.soupulsar.infrastructure.gateway.asaas;

import com.asaas.apisdk.exceptions.ApiError;
import com.asaas.apisdk.models.CustomerSaveRequestDto;
import com.soupulsar.application.interfaces.CustomerGateway;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.infrastructure.exceptions.FailedAsaasCustomerException;
import com.soupulsar.infrastructure.gateway.asaas.client.AsaasClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsaasCustomerGateway implements CustomerGateway {

    private final AsaasClient asaasSdk;

    @Override
    public String ensureCustomerExists(User user, ClientProfile client) {
        if (client.hasExternalCustomerId()) {
            return client.getExternalCustomerId();
        }
        long startedAt = System.nanoTime();
        try {
            var request = buildCustomerRequest(user);
            log.info("Asaas customer creation started: clientId={}", user.getUserId());
            var response = asaasSdk.createCustomer(request);
            log.info("Asaas customer creation succeeded: clientId={}, durationMs={}",
                    user.getUserId(), elapsedMillis(startedAt));
            return response.id();

        } catch (Exception e) {
            log.error("Asaas customer creation failed: clientId={}, exceptionType={}, httpStatus={}, durationMs={}",
                    user.getUserId(), e.getClass().getSimpleName(), httpStatus(e), elapsedMillis(startedAt));
            throw new FailedAsaasCustomerException("Failed to ensure customer exists in Asaas", e);
        }
    }

    private CustomerSaveRequestDto buildCustomerRequest(User user) {
        return CustomerSaveRequestDto.builder()
                .name(user.getName())
                .email(user.getEmail())
                .cpfCnpj(user.getCpf())
                .phone(user.getTelephone())
                .province(user.getAddress().getNeighbourhood())
                .postalCode(user.getAddress().getZipCode())
                .externalReference(user.getUserId().toString())
                .build();
    }

    private Integer httpStatus(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiError apiError) {
                return apiError.getStatus();
            }
        }
        return null;
    }

    private long elapsedMillis(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}