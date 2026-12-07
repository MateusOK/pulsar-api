package com.soupulsar.domain.session;

import com.soupulsar.domain.exceptions.InvalidSessionStateException;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SessionTest {

    @Test
    void scheduleSessionCreatesAwaitingPayment() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        LocalDateTime end = start.plusHours(1);

        Session s = Session.scheduleSession(specialistId, clientId, start, end);

        assertNotNull(s.getSessionId());
        assertEquals(specialistId, s.getSpecialistId());
        assertEquals(clientId, s.getClientId());
        assertEquals(start, s.getStartAt());
        assertEquals(end, s.getEndAt());
        assertEquals(SessionStatus.AWAITING_PAYMENT, s.getStatus());
        assertTrue(s.isAwaitingPayment());
    }

    @Test
    void restoreReturnsGivenState() {
        UUID sid = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();

        Session s = Session.restore(sid, specialistId, clientId, now, now.plusHours(1), SessionStatus.CONFIRMED);

        assertEquals(sid, s.getSessionId());
        assertEquals(SessionStatus.CONFIRMED, s.getStatus());
    }

    @Test
    void confirmPaymentTransitionsWhenAwaiting() {
        Session s = Session.scheduleSession(UUID.randomUUID(), UUID.randomUUID(), LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(1).plusHours(1));
        s.confirmPayment();
        assertEquals(SessionStatus.CONFIRMED, s.getStatus());
    }

    @Test
    void confirmPaymentThrowsIfNotAwaiting() {
        Session s = Session.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), LocalDateTime.now(), LocalDateTime.now().plusHours(1), SessionStatus.CONFIRMED);
        assertThrows(InvalidSessionStateException.class, s::confirmPayment);
    }

    @Test
    void cancelSessionAllowedUnlessAlreadyCancelledOrCompleted() {
        // cancel from awaiting
        Session s1 = Session.scheduleSession(UUID.randomUUID(), UUID.randomUUID(), LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(1).plusHours(1));
        s1.cancelSession();
        assertEquals(SessionStatus.CANCELLED, s1.getStatus());

        // cancel from confirmed
        Session s2 = Session.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), LocalDateTime.now(), LocalDateTime.now().plusHours(1), SessionStatus.CONFIRMED);
        s2.cancelSession();
        assertEquals(SessionStatus.CANCELLED, s2.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"CANCELLED", "COMPLETED", "NO_SHOW"})
    void cancelSessionThrowsFromTerminalStates(SessionStatus terminalStatus) {
        Session session = withStatus(terminalStatus);
        assertThrows(InvalidSessionStateException.class, session::cancelSession);
        assertEquals(terminalStatus, session.getStatus());
    }

    @Test
    void cancelSessionThrowsFromPendingCompletionViaRegularFlow() {
        Session session = withStatus(SessionStatus.PENDING_COMPLETION);
        assertThrows(InvalidSessionStateException.class, session::cancelSession);
        assertEquals(SessionStatus.PENDING_COMPLETION, session.getStatus());
    }

    @Test
    void markAsPendingCompletionTransitionsFromConfirmed() {
        Session session = withStatus(SessionStatus.CONFIRMED);
        session.markAsPendingCompletion();
        assertEquals(SessionStatus.PENDING_COMPLETION, session.getStatus());
        assertTrue(session.isPendingCompletion());
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "PENDING_COMPLETION", "CANCELLED", "COMPLETED", "NO_SHOW"})
    void markAsPendingCompletionThrowsWhenNotConfirmed(SessionStatus status) {
        Session session = withStatus(status);
        assertThrows(InvalidSessionStateException.class, session::markAsPendingCompletion);
        assertEquals(status, session.getStatus());
    }

    @Test
    void completeSessionTransitionsFromPendingCompletion() {
        Session session = withStatus(SessionStatus.PENDING_COMPLETION);
        session.completeSession();
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        assertTrue(session.isCompleted());
    }

    @Test
    void completeSessionThrowsWhenConfirmed() {
        Session session = withStatus(SessionStatus.CONFIRMED);
        assertThrows(InvalidSessionStateException.class, session::completeSession);
        assertEquals(SessionStatus.CONFIRMED, session.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "CONFIRMED", "CANCELLED", "COMPLETED", "NO_SHOW"})
    void completeSessionThrowsWhenNotPendingCompletion(SessionStatus status) {
        Session session = withStatus(status);
        assertThrows(InvalidSessionStateException.class, session::completeSession);
    }

    @Test
    void cancelPendingCompletionTransitionsToCancelled() {
        Session session = withStatus(SessionStatus.PENDING_COMPLETION);
        session.cancelPendingCompletion();
        assertEquals(SessionStatus.CANCELLED, session.getStatus());
        assertTrue(session.isCancelled());
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "CONFIRMED", "CANCELLED", "COMPLETED", "NO_SHOW"})
    void cancelPendingCompletionThrowsWhenNotPendingCompletion(SessionStatus status) {
        Session session = withStatus(status);
        assertThrows(InvalidSessionStateException.class, session::cancelPendingCompletion);
    }

    @Test
    void markAsNoShowTransitionsFromPendingCompletion() {
        Session session = withStatus(SessionStatus.PENDING_COMPLETION);
        session.markAsNoShow();
        assertEquals(SessionStatus.NO_SHOW, session.getStatus());
        assertTrue(session.isNoShow());
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "CONFIRMED", "CANCELLED", "COMPLETED", "NO_SHOW"})
    void markAsNoShowThrowsWhenNotPendingCompletion(SessionStatus status) {
        Session session = withStatus(status);
        assertThrows(InvalidSessionStateException.class, session::markAsNoShow);
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "PENDING_COMPLETION", "CANCELLED", "COMPLETED", "NO_SHOW"})
    void rescheduleSessionThrowsWhenNotConfirmed(SessionStatus status) {
        Session session = withStatus(status);
        LocalDateTime newStart = LocalDateTime.of(2026, 5, 20, 10, 0);
        assertThrows(InvalidSessionStateException.class, () -> session.rescheduleSession(newStart, newStart.plusHours(1)));
    }

    private static Session withStatus(SessionStatus status) {
        LocalDateTime start = LocalDateTime.of(2026, 5, 12, 9, 0);
        return Session.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), start, start.plusHours(1), status);
    }

    @Test
    void overlapsDetectsOverlapAndNonOverlap() {
        LocalDateTime aStart = LocalDateTime.of(2026, 5, 12, 9, 0);
        LocalDateTime aEnd = aStart.plusHours(2); // 9-11
        Session a = Session.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), aStart, aEnd, SessionStatus.AWAITING_PAYMENT);

        // overlapping: 10-12
        assertTrue(a.overlaps(LocalDateTime.of(2026,5,12,10,0), LocalDateTime.of(2026,5,12,12,0)));

        // non overlapping: 11-12 (end at 11 equals start at 11 -> not overlap)
        assertFalse(a.overlaps(LocalDateTime.of(2026,5,12,11,0), LocalDateTime.of(2026,5,12,12,0)));
    }

    @Test
    void belongsToChecksClientAndSpecialist() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        Session s = Session.scheduleSession(specialistId, clientId, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(1).plusHours(1));

        assertTrue(s.belongsTo(clientId, specialistId));
        assertFalse(s.belongsTo(UUID.randomUUID(), specialistId));
    }
}

