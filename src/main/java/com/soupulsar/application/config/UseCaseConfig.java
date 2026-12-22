package com.soupulsar.application.config;

import com.soupulsar.application.client.GetClientNextAppointmentUseCase;
import com.soupulsar.application.client.GetClientSessionsUseCase;
import com.soupulsar.application.interfaces.*;
import com.soupulsar.application.notification.*;
import com.soupulsar.application.partner.*;
import com.soupulsar.application.review.CreateReviewUseCase;
import com.soupulsar.application.review.GetSpecialistReviewsUseCase;
import com.soupulsar.application.review.ReviewContentValidator;
import com.soupulsar.application.security.JwtService;
import com.soupulsar.application.security.PasswordHasher;
import com.soupulsar.application.session.*;
import com.soupulsar.application.session.shared.SessionAvailabilityChecker;
import com.soupulsar.application.specialist.availability.*;
import com.soupulsar.application.specialist.block.CreateAvailabilityBlockUseCase;
import com.soupulsar.application.specialist.block.DeleteAvailabilityBlockUseCase;
import com.soupulsar.application.specialist.block.GetSpecialistAvailabilityBlocksUseCase;
import com.soupulsar.application.specialist.calendar.GetSessionDetailsUseCase;
import com.soupulsar.application.specialist.calendar.GetSpecialistCalendarUseCase;
import com.soupulsar.application.specialist.shared.WhatsAppLinkGenerator;
import com.soupulsar.application.specialist.shared.daterange.DateRangeFactory;
import com.soupulsar.application.specialist.shared.summary.SessionStatisticsCalculator;
import com.soupulsar.application.usecase.auth.*;
import com.soupulsar.application.usecase.payment.CreatePaymentUseCase;
import com.soupulsar.application.usecase.payment.HandlePaymentWebhookUseCase;
import com.soupulsar.application.usecase.payment.ProcessPaymentUseCase;
import com.soupulsar.application.specialist.GetAllSpecialistsUseCase;
import com.soupulsar.application.specialist.GetDailyAvailabilityUseCase;
import com.soupulsar.application.specialist.dashboard.GetSpecialistDashboardUseCase;
import com.soupulsar.application.specialist.GetSpecialistDetailsUseCase;
import com.soupulsar.application.usecase.user.GetAllUsersUseCase;
import com.soupulsar.application.usecase.user.GetUserByIdUseCase;
import com.soupulsar.application.usecase.user.GetUserProfileUseCase;
import com.soupulsar.application.usecase.user.UpdateUserProfileUseCase;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;

@Configuration
public class UseCaseConfig {

    @Bean
    public CreateAvailabilityUseCase createAvailabilityUseCase(AvailabilityRepository availabilityRepository) {
        return new CreateAvailabilityUseCase(availabilityRepository);
    }

    @Bean
    public ScheduleSessionUseCase scheduleSessionUseCase(SessionRepository sessionRepository, SessionAvailabilityChecker sessionAvailabilityChecker, SecurityUtils securityUtils, UserRepository userRepository) {
        return new ScheduleSessionUseCase(sessionRepository, sessionAvailabilityChecker, securityUtils, userRepository);
    }

    @Bean
    public ConfirmSessionUseCase confirmSessionUseCase(SessionRepository sessionRepository, ApplicationEventPublisher eventPublisher) {
        return new ConfirmSessionUseCase(sessionRepository, eventPublisher);
    }

    @Bean
    public CancelSessionUseCase cancelSessionUseCase(SessionRepository sessionRepository, PaymentRepository paymentRepository, PaymentGateway paymentGateway, SecurityUtils securityUtils, Clock clock, ApplicationEventPublisher eventPublisher,
                                                     com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository occupancyRepository) {
        return new CancelSessionUseCase(sessionRepository, paymentRepository, paymentGateway, securityUtils, clock, eventPublisher, occupancyRepository);
    }

    @Bean
    public CompleteSessionUseCase completeSessionUseCase(SecurityUtils securityUtils, SessionRepository sessionRepository, ReviewRepository reviewRepository, ApplicationEventPublisher eventPublisher) {
        return new CompleteSessionUseCase(securityUtils, sessionRepository, reviewRepository, eventPublisher);
    }

    @Bean
    public RequestSessionCompletionUseCase requestSessionCompletionUseCase(SessionRepository sessionRepository, ApplicationEventPublisher eventPublisher) {
        return new RequestSessionCompletionUseCase(sessionRepository, eventPublisher);
    }

    @Bean
    public SessionAvailabilityChecker sessionAvailabilityChecker(SessionRepository sessionRepository, AvailabilityRepository availabilityRepository, AvailabilityBlockRepository availabilityBlockRepository) {
        return new SessionAvailabilityChecker(sessionRepository, availabilityRepository, availabilityBlockRepository);
    }

    @Bean
    public AuthenticateUserUseCase authenticateUserUseCase(UserRepository userRepository, PasswordHasher passwordHasher, JwtService jwtService) {
        return new AuthenticateUserUseCase(userRepository, passwordHasher, jwtService);
    }

    @Bean
    public RegistrationUseCase registrationUseCase(UserRepository userRepository, ClientProfileRepository clientProfileRepository,
                                                   SpecialistProfileRepository specialistProfileRepository, PasswordHasher passwordHasher) {
        return new RegistrationUseCase(userRepository, clientProfileRepository, specialistProfileRepository,passwordHasher);
    }
    @Bean
    public GetAllUsersUseCase getAllUsersUseCase(UserRepository userRepository) {
        return new GetAllUsersUseCase(userRepository);
    }

    @Bean
    public GetUserByIdUseCase getUserByIdUseCase(UserRepository userRepository) {
        return new GetUserByIdUseCase(userRepository);
    }

    @Bean
    public GetAllSpecialistsUseCase getAllSpecialistsUseCase(SpecialistProfileRepository specialistProfileRepository,
                                                             UserRepository userRepository,
                                                             SessionRepository sessionRepository,
                                                             ReviewRepository reviewRepository) {
        return new GetAllSpecialistsUseCase(specialistProfileRepository, userRepository, sessionRepository, reviewRepository);
    }

    @Bean
    GetSpecialistDetailsUseCase getSpecialistDetailsUseCase(SpecialistProfileRepository specialistRepository,
                                                     UserRepository userRepository,
                                                     SessionRepository sessionRepository) {
        return new GetSpecialistDetailsUseCase(specialistRepository, userRepository, sessionRepository);
    }

    @Bean
    GetDailyAvailabilityUseCase getDailyAvailabilityUseCase(SessionRepository sessionRepository,
                                                     AvailabilityRepository availabilityRepository,
                                                     AvailabilityBlockRepository availabilityBlockRepository,
                                                     com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository occupancyRepository,
                                                     Clock clock) {
        return new GetDailyAvailabilityUseCase(sessionRepository, availabilityRepository, availabilityBlockRepository, occupancyRepository, clock);
    }

    @Bean
    public GetUserProfileUseCase getUserProfileUseCase(ClientProfileRepository clientProfileRepository,
                                                       SpecialistProfileRepository specialistProfileRepository,
                                                       UserRepository userRepository,
                                                       SecurityUtils securityUtils) {
        return new GetUserProfileUseCase(clientProfileRepository, specialistProfileRepository, userRepository, securityUtils);
    }

    @Bean
    public UpdateUserProfileUseCase updateUserProfileUseCase(ClientProfileRepository clientProfileRepository,
                                                             SpecialistProfileRepository specialistProfileRepository,
                                                             UserRepository userRepository,
                                                             SecurityUtils securityUtils) {
        return new UpdateUserProfileUseCase(securityUtils, userRepository, clientProfileRepository, specialistProfileRepository);
    }

    @Bean
    public SecurityUtils securityUtils(UserRepository userRepository) {
        return new SecurityUtils(userRepository);
    }

    @Bean
    public ChangePasswordUseCase changePasswordUseCase(UserRepository userRepository, PasswordEncoder passwordEncoder, SecurityUtils securityUtils) {
        return new ChangePasswordUseCase(userRepository, passwordEncoder, securityUtils);
    }

    @Bean
    public CreatePaymentUseCase createPaymentUseCase(PaymentRepository paymentRepository, PaymentSplitRuleRepository paymentSplitRuleRepository,
                                         SpecialistProfileRepository specialistProfileRepository, UserRepository userRepository, SessionRepository sessionRepository,
                                         ClientPartnerBenefitRepository benefitRepository, PartnerDiscountRepository partnerDiscountRepository,
                                         SecurityUtils securityUtils, ProcessPaymentUseCase processPaymentUseCase) {
        return new CreatePaymentUseCase(paymentRepository, paymentSplitRuleRepository, specialistProfileRepository, userRepository, sessionRepository,
                benefitRepository, partnerDiscountRepository, securityUtils, processPaymentUseCase);
    }

    @Bean
    public ProcessPaymentUseCase processPaymentUseCase(PaymentRepository paymentRepository, ClientProfileRepository clientProfileRepository,
                                                       SpecialistProfileRepository specialistProfileRepository, UserRepository userRepository,
                                                       CustomerGateway customerGateway, PaymentGateway paymentGateway, SessionRepository sessionRepository,
                                                       com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository bookingAttemptRepository,
                                                       com.soupulsar.application.usecase.payment.PaymentStateService paymentStateService) {
        return new ProcessPaymentUseCase(paymentRepository, clientProfileRepository, specialistProfileRepository,userRepository,
                customerGateway, paymentGateway, sessionRepository, bookingAttemptRepository, paymentStateService);
    }

    @Bean
    public HandlePaymentWebhookUseCase handlePaymentWebhookUseCase(WebhookEventRepository webhookRepository, PaymentRepository paymentRepository,
                                                                   ConfirmSessionUseCase confirmSessionUseCase,
                                                                   com.soupulsar.application.booking.ConfirmBookingAttemptUseCase confirmBookingAttemptUseCase) {
        return new HandlePaymentWebhookUseCase(webhookRepository, paymentRepository, confirmSessionUseCase, confirmBookingAttemptUseCase);
    }

    @Bean
    public RequestPasswordResetUseCase requestPasswordResetUseCase (UserRepository userRepository, TokenGenerator tokenGenerator,
                                                                    PasswordResetTokenRepository passwordResetTokenRepository, EmailGateway emailGateway,
                                                                    @Value("${app.frontend.url}") String passwordResetUrl) {
        return new RequestPasswordResetUseCase(userRepository, tokenGenerator, passwordResetTokenRepository, emailGateway, passwordResetUrl);
    }

    @Bean
    public ResetPasswordUseCase resetPasswordUseCase (PasswordEncoder passwordEncoder, UserRepository userRepository, PasswordResetTokenRepository passwordResetTokenRepository) {
        return new ResetPasswordUseCase(passwordEncoder, userRepository, passwordResetTokenRepository);
    }

    @Bean
    public GetSpecialistDashboardUseCase getSpecialistDashboardUseCase(SessionRepository sessionRepository, UserRepository userRepository, SecurityUtils securityUtils,
                                                                       Clock clock, SessionStatisticsCalculator sessionStatisticsCalculator, DateRangeFactory  dateRangeFactory, WhatsAppLinkGenerator  whatsAppLinkGenerator) {
        return new GetSpecialistDashboardUseCase(sessionRepository, userRepository, securityUtils, dateRangeFactory, sessionStatisticsCalculator, whatsAppLinkGenerator, clock);
    }

    @Bean
    public GetSpecialistCalendarUseCase getSpecialistCalendarUseCase(SecurityUtils securityUtils, SessionRepository sessionRepository,
                                                                 SessionStatisticsCalculator sessionStatisticsCalculator, DateRangeFactory dateRangeFactory, Clock clock) {
        return new GetSpecialistCalendarUseCase(securityUtils, sessionRepository, sessionStatisticsCalculator, dateRangeFactory, clock);
    }

    @Bean
    public GetSessionDetailsUseCase getSessionDetailsUseCase(SecurityUtils securityUtils, SessionRepository sessionRepository, UserRepository userRepository, WhatsAppLinkGenerator whatsAppLinkGenerator) {
        return new GetSessionDetailsUseCase(securityUtils, sessionRepository, userRepository, whatsAppLinkGenerator);
    }

    @Bean
    public UpdateAvailabilityUseCase updateAvailabilityUseCase(AvailabilityRepository availabilityRepository, SessionRepository sessionRepository) {
        return new UpdateAvailabilityUseCase(availabilityRepository, sessionRepository);
    }

    @Bean
    public DeleteAvailabilityUseCase deleteAvailabilityUseCase(AvailabilityRepository availabilityRepository, SessionRepository sessionRepository) {
        return new DeleteAvailabilityUseCase(availabilityRepository, sessionRepository);
    }

    @Bean
    public CreateAvailabilityBlockUseCase createAvailabilityBlockUseCase(AvailabilityBlockRepository availabilityBlockRepository, SessionRepository sessionRepository) {
        return new CreateAvailabilityBlockUseCase(availabilityBlockRepository, sessionRepository);
    }

    @Bean
    public DeleteAvailabilityBlockUseCase deleteAvailabilityBlockUseCase(AvailabilityBlockRepository availabilityBlockRepository) {
        return new DeleteAvailabilityBlockUseCase(availabilityBlockRepository);
    }

    @Bean
    public UpdateAvailabilityDayUseCase updateAvailabilityDayUseCase(AvailabilityRepository availabilityRepository, SessionRepository sessionRepository, SecurityUtils securityUtils) {
        return new UpdateAvailabilityDayUseCase(availabilityRepository, sessionRepository, securityUtils);
    }

    @Bean
    public GetSpecialistAvailabilitiesUseCase getSpecialistAvailabilitiesUseCase(AvailabilityRepository availabilityRepository, SecurityUtils securityUtils) {
        return new GetSpecialistAvailabilitiesUseCase(availabilityRepository, securityUtils);
    }

    @Bean
    public GetSpecialistAvailabilityBlocksUseCase getSpecialistAvailabilityBlocksUseCase(AvailabilityBlockRepository availabilityBlockRepository, SecurityUtils securityUtils) {
        return new GetSpecialistAvailabilityBlocksUseCase(availabilityBlockRepository, securityUtils);
    }

    @Bean
    public RescheduleSessionUseCase rescheduleSessionUseCase(SessionRepository sessionRepository, SecurityUtils securityUtils, SessionAvailabilityChecker sessionAvailabilityChecker, ApplicationEventPublisher eventPublisher,
                                                             com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository occupancyRepository) {
        return new RescheduleSessionUseCase(securityUtils, sessionRepository, sessionAvailabilityChecker, eventPublisher, occupancyRepository);
    }

    @Bean
    public RequestPartnerDiscountCodeUseCase requestPartnerDiscountCodeUseCase(SecurityUtils securityUtils, PartnerRepository partnerRepository,
                                                                               PartnerEligibilityRepository partnerEligibilityRepository,
                                                                               PartnerDiscountRepository partnerDiscountRepository,
                                                                               PartnerDiscountCodeRepository partnerDiscountCodeRepository,
                                                                               ClientPartnerBenefitRepository clientPartnerBenefitRepository,
                                                                               TokenGenerator tokenGenerator, TokenHasher tokenHasher,
                                                                               ApplicationEventPublisher eventPublisher, Clock clock) {
        return new RequestPartnerDiscountCodeUseCase(securityUtils, partnerRepository, partnerEligibilityRepository,
                partnerDiscountRepository, partnerDiscountCodeRepository, clientPartnerBenefitRepository,
                tokenGenerator, tokenHasher, eventPublisher, clock);
    }

    @Bean
    public RedeemPartnerDiscountCodeUseCase redeemPartnerDiscountCodeUseCase(SecurityUtils securityUtils, PartnerRepository partnerRepository,
                                                                             PartnerDiscountRepository partnerDiscountRepository,
                                                                             PartnerDiscountCodeRepository partnerDiscountCodeRepository,
                                                                             ClientPartnerBenefitRepository clientPartnerBenefitRepository,
                                                                             TokenHasher tokenHasher, Clock clock) {
        return new RedeemPartnerDiscountCodeUseCase(securityUtils, partnerRepository, partnerDiscountRepository,
                partnerDiscountCodeRepository, clientPartnerBenefitRepository, tokenHasher, clock);
    }

    @Bean
    public CreatePartnerUseCase createPartnerUseCase(PartnerRepository partnerRepository) {
        return new CreatePartnerUseCase(partnerRepository);
    }

    @Bean
    public CreatePartnerEligibilityUseCase createPartnerEligibilityUseCase(PartnerEligibilityRepository partnerEligibilityRepository) {
        return new CreatePartnerEligibilityUseCase(partnerEligibilityRepository);
    }

    @Bean
    public CreatePartnerDiscountUseCase createPartnerDiscountUseCase(PartnerDiscountRepository partnerDiscountRepository, Clock clock) {
        return new CreatePartnerDiscountUseCase(partnerDiscountRepository, clock);
    }

    @Bean
    public GetClientSessionsUseCase getClientSessionsUseCase(Clock clock,
                                                             SecurityUtils securityUtils,
                                                             SessionRepository sessionRepository,
                                                             UserRepository userRepository,
                                                             SpecialistProfileRepository specialistProfileRepository) {
        return new GetClientSessionsUseCase(clock, securityUtils, sessionRepository, userRepository, specialistProfileRepository);
    }

    @Bean
    public GetClientNextAppointmentUseCase getClientNextAppointmentUseCase(Clock clock,
                                                                           SecurityUtils securityUtils,
                                                                           UserRepository userRepository,
                                                                           SessionRepository sessionRepository) {
        return new GetClientNextAppointmentUseCase(clock, securityUtils, userRepository, sessionRepository);
    }

    @Bean
    public ReviewContentValidator reviewContentValidator() {
        return new ReviewContentValidator();
    }

    @Bean
    public CreateReviewUseCase createReviewUseCase(
            SecurityUtils securityUtils,
            SpecialistProfileRepository specialistProfileRepository,
            SessionRepository sessionRepository,
            ReviewRepository reviewRepository,
            ReviewContentValidator reviewContentValidator,
            ReviewModerationGateway reviewModerationGateway
    ) {
        return new CreateReviewUseCase(
                securityUtils,
                specialistProfileRepository,
                sessionRepository,
                reviewRepository,
                reviewContentValidator,
                reviewModerationGateway
        );
    }

    @Bean
    public GetSpecialistReviewsUseCase getSpecialistReviewsUseCase(
            SpecialistProfileRepository specialistProfileRepository,
            ReviewRepository reviewRepository
    ) {
        return new GetSpecialistReviewsUseCase(
                specialistProfileRepository,
                reviewRepository
        );
    }

    @Bean
    public GetNotificationsUseCase getNotificationsUseCase(SecurityUtils securityUtils, NotificationRepository notificationRepository) {
        return new GetNotificationsUseCase(securityUtils, notificationRepository);
    }

    @Bean
    public CountUnreadNotificationsUseCase countUnreadNotificationsUseCase(SecurityUtils securityUtils, NotificationRepository notificationRepository) {
        return new CountUnreadNotificationsUseCase(securityUtils, notificationRepository);
    }

    @Bean
    public MarkNotificationAsReadUseCase markNotificationAsReadUseCase(SecurityUtils securityUtils, NotificationRepository notificationRepository, Clock clock) {
        return new MarkNotificationAsReadUseCase(securityUtils, notificationRepository, clock);
    }

    @Bean
    public MarkAllNotificationsAsReadUseCase markAllNotificationsAsReadUseCase(SecurityUtils securityUtils, NotificationRepository notificationRepository, Clock clock) {
        return new MarkAllNotificationsAsReadUseCase(securityUtils, notificationRepository, clock);
    }

}
