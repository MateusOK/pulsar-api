package com.soupulsar.api.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.soupulsar.application.dto.request.ScheduleSessionRequest;
import com.soupulsar.application.dto.response.ScheduleSessionResponse;
import com.soupulsar.application.session.CancelSessionUseCase;
import com.soupulsar.application.session.CompleteSessionUseCase;
import com.soupulsar.application.session.RescheduleSessionUseCase;
import com.soupulsar.application.session.ScheduleSessionUseCase;
import com.soupulsar.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SessionControllerTest {

    private ScheduleSessionUseCase scheduleSessionUseCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        scheduleSessionUseCase = mock(ScheduleSessionUseCase.class);
        SessionController controller = new SessionController(
                scheduleSessionUseCase,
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "specialistId": null,
                                  "startTime": null,
                                  "endTime": null
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(scheduleSessionUseCase);
    }

    @Test
    void shouldAcceptScheduleRequestWithoutLegacyClientId() throws Exception {
        UUID specialistId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        LocalDateTime end = start.plusHours(1);
        when(scheduleSessionUseCase.execute(any(ScheduleSessionRequest.class)))
                .thenReturn(new ScheduleSessionResponse(sessionId, specialistId, UUID.randomUUID(), start, end));

        mockMvc.perform(post("/api/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "specialistId": "%s",
                                  "startTime": "%s",
                                  "endTime": "%s"
                                }
                                """.formatted(specialistId, start, end)))
                .andExpect(status().isCreated());

        ArgumentCaptor<ScheduleSessionRequest> captor = ArgumentCaptor.forClass(ScheduleSessionRequest.class);
        verify(scheduleSessionUseCase).execute(captor.capture());
        assertNull(captor.getValue().clientId());
    }
}
