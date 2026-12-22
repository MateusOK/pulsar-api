package com.soupulsar.api.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.soupulsar.application.dto.request.ScheduleSessionRequest;
import com.soupulsar.application.booking.BookingAttemptResponse;
import com.soupulsar.application.booking.BookingAttemptService;
import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import com.soupulsar.application.session.CancelSessionUseCase;
import com.soupulsar.application.session.CompleteSessionUseCase;
import com.soupulsar.application.session.RescheduleSessionUseCase;
import com.soupulsar.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SessionControllerTest {

    private BookingAttemptService bookingAttemptService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        bookingAttemptService = mock(BookingAttemptService.class);
        SessionController controller = new SessionController(
                bookingAttemptService,
                mock(CancelSessionUseCase.class),
                mock(RescheduleSessionUseCase.class),
                mock(CompleteSessionUseCase.class)
        );

        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    void shouldRejectMissingRequiredScheduleFields() throws Exception {
        mockMvc.perform(post("/api/sessions")
                        .header("Idempotency-Key", "validation-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "specialistId": null,
                                  "startTime": null,
                                  "endTime": null
                                }
                                """))
                .andExpect(status().isBadRequest());

    }

    @Test
    void schedulingCreatesBookingAttemptInsteadOfSession() throws Exception {
        UUID specialistId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        LocalDateTime end = start.plusHours(1);
        when(bookingAttemptService.startLegacyScheduleRequest(null, specialistId, start, end, "key-1"))
                .thenReturn(new BookingAttemptResponse(attemptId, UUID.randomUUID(), null, BookingAttemptStatus.PENDING_PAYMENT,
                        com.soupulsar.domain.model.enums.PaymentStatus.CREATED, null, start.toInstant(java.time.ZoneOffset.UTC)));

        mockMvc.perform(post("/api/sessions")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "specialistId": "%s",
                                  "startTime": "%s",
                                  "endTime": "%s"
                                }
                                """.formatted(specialistId, start, end)))
                .andExpect(status().isCreated());
    }
}
