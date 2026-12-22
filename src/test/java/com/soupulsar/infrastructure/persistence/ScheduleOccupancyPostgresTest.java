package com.soupulsar.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ScheduleOccupancyPostgresTest {
    private static final String JDBC_URL = System.getenv("TEST_PG_JDBC_URL");
    private static final String DB_USER = System.getenv().getOrDefault("TEST_PG_USER", "postgres");
    private static final String DB_PASSWORD = System.getenv().getOrDefault("TEST_PG_PASSWORD", "test");

    @BeforeAll
    static void migrate() {
        assumeTrue(JDBC_URL != null, "Set TEST_PG_JDBC_URL to run PostgreSQL integration test");
        Flyway.configure().dataSource(JDBC_URL, DB_USER, DB_PASSWORD).locations("classpath:db/migration").load().migrate();
    }

    @Test
    void exclusionConstraintAllowsOnlyOneOverlappingOccupancy() throws Exception {
        UUID specialist = UUID.randomUUID();
        UUID clientA = UUID.randomUUID();
        UUID clientB = UUID.randomUUID();
        UUID attemptA = UUID.randomUUID();
        UUID attemptB = UUID.randomUUID();
        insertUser(specialist, "SPECIALIST");
        insertUser(clientA, "CLIENT");
        insertUser(clientB, "CLIENT");
        insertAttempt(attemptA, clientA, specialist, "14:00", "15:00");
        insertAttempt(attemptB, clientB, specialist, "14:30", "15:30");

        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> insertOccupancy(start, specialist, attemptA, succeeded));
            var b = pool.submit(() -> insertOccupancy(start, specialist, attemptB, succeeded));
            start.countDown();
            a.get(); b.get();
            assertEquals(1, succeeded.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void confirmedSessionOccupancyConflictsWithNewReservation() throws Exception {
        UUID specialist = UUID.randomUUID();
        UUID client = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        UUID attempt = UUID.randomUUID();
        insertUser(specialist, "SPECIALIST");
        insertUser(client, "CLIENT");
        insertSession(session, specialist, client, "16:00", "17:00");
        insertConfirmedOccupancy(session, specialist);
        insertAttempt(attempt, client, specialist, "16:30", "17:30");

        assertThrows(SQLException.class, () -> insertReservedOccupancy(attempt, specialist));
    }

    @Test
    void paymentAndProcessingJobCanBeLinkedToAttemptWithoutSession() throws Exception {
        UUID specialist = UUID.randomUUID();
        UUID client = UUID.randomUUID();
        UUID attempt = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        insertUser(specialist, "SPECIALIST");
        insertUser(client, "CLIENT");
        insertAttempt(attempt, client, specialist, "18:00", "19:00");
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO payments(id,client_id,specialist_id,booking_attempt_id,payment_method,payment_status) " +
                    "VALUES ('" + payment + "','" + client + "','" + specialist + "','" + attempt + "','PIX','CREATED')");
            s.execute("INSERT INTO payment_processing_jobs(id,payment_id,status) VALUES ('" + UUID.randomUUID() + "','" + payment + "','QUEUED')");
            assertThrows(SQLException.class, () -> s.execute("INSERT INTO payments(id,client_id,specialist_id,payment_method,payment_status) " +
                    "VALUES ('" + UUID.randomUUID() + "','" + client + "','" + specialist + "','PIX','CREATED')"));
        }
    }

    @Test
    void expirationAndPaymentConfirmationRaceHasExactlyOneWinner() throws Exception {
        UUID specialist = UUID.randomUUID(), client = UUID.randomUUID(), attempt = UUID.randomUUID(), payment = UUID.randomUUID();
        insertUser(specialist, "SPECIALIST"); insertUser(client, "CLIENT");
        insertAttempt(attempt, client, specialist, "20:00", "21:00");
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO payments(id,client_id,specialist_id,booking_attempt_id,payment_method,payment_status) VALUES ('" + payment + "','" + client + "','" + specialist + "','" + attempt + "','PIX','CREATED')");
            s.execute("INSERT INTO schedule_occupancies(id,specialist_id,start_at,end_at,status,booking_attempt_id) SELECT gen_random_uuid(), specialist_id,start_at,end_at,'RESERVED',id FROM booking_attempts WHERE id='" + attempt + "'");
        }
        CountDownLatch ready = new CountDownLatch(2), go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var confirmation = pool.submit((Callable<Void>) () -> { raceTransition(attempt, payment, specialist, client, true, ready, go); return null; });
            var expiration = pool.submit((Callable<Void>) () -> { raceTransition(attempt, payment, specialist, client, false, ready, go); return null; });
            ready.await(); go.countDown(); confirmation.get(); expiration.get();
        } finally { pool.shutdownNow(); }

        try (Connection c = connection(); Statement s = c.createStatement();
             var rs = s.executeQuery("SELECT b.status,p.payment_status,o.status,(SELECT count(*) FROM sessions x WHERE x.client_id=b.client_id AND x.specialist_id=b.specialist_id AND x.start_at=b.start_at) FROM booking_attempts b JOIN payments p ON p.booking_attempt_id=b.id OR (p.session_id IS NOT NULL AND p.client_id=b.client_id AND p.specialist_id=b.specialist_id) JOIN schedule_occupancies o ON o.specialist_id=b.specialist_id AND o.start_at=b.start_at WHERE b.id='" + attempt + "'")) {
            org.junit.jupiter.api.Assertions.assertTrue(rs.next());
            String attemptStatus = rs.getString(1), paymentStatus = rs.getString(2), occupancyStatus = rs.getString(3);
            long sessionCount = rs.getLong(4);
            assertTrue("CONSUMED".equals(attemptStatus) || "EXPIRED".equals(attemptStatus));
            if ("CONSUMED".equals(attemptStatus)) {
                assertEquals("PAID", paymentStatus); assertEquals("CONFIRMED", occupancyStatus); assertEquals(1, sessionCount);
            } else {
                assertEquals("CANCELLED", paymentStatus); assertEquals("EXPIRED", occupancyStatus); assertEquals(0, sessionCount);
            }
        }
    }

    @Test
    void onlyOneConcurrentWorkerCanClaimExternalPaymentCreation() throws Exception {
        UUID specialist = UUID.randomUUID(), client = UUID.randomUUID(), attempt = UUID.randomUUID(), payment = UUID.randomUUID();
        insertUser(specialist, "SPECIALIST"); insertUser(client, "CLIENT");
        insertAttempt(attempt, client, specialist, "21:00", "22:00");
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO payments(id,client_id,specialist_id,booking_attempt_id,payment_method,payment_status) " +
                    "VALUES ('" + payment + "','" + client + "','" + specialist + "','" + attempt + "','PIX','CREATED')");
        }

        CountDownLatch ready = new CountDownLatch(2), go = new CountDownLatch(1);
        AtomicInteger acquired = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit((Callable<Void>) () -> { claimExternalCreate(payment, ready, go, acquired); return null; });
            var b = pool.submit((Callable<Void>) () -> { claimExternalCreate(payment, ready, go, acquired); return null; });
            ready.await(); go.countDown(); a.get(); b.get();
            assertEquals(1, acquired.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void manualReviewIsPersistedAndConcurrentAdminResolutionIsSingleWinner() throws Exception {
        UUID specialist = UUID.randomUUID(), client = UUID.randomUUID(), admin = UUID.randomUUID();
        UUID attempt = UUID.randomUUID(), payment = UUID.randomUUID(), job = UUID.randomUUID();
        insertUser(specialist, "SPECIALIST"); insertUser(client, "CLIENT"); insertUser(admin, "ADMIN");
        insertAttempt(attempt, client, specialist, "22:00", "23:00");
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO payments(id,client_id,specialist_id,booking_attempt_id,payment_method,payment_status) " +
                    "VALUES ('" + payment + "','" + client + "','" + specialist + "','" + attempt + "','PIX','CREATED')");
            s.execute("INSERT INTO payment_processing_jobs(id,payment_id,status,attempts,last_error) " +
                    "VALUES ('" + job + "','" + payment + "','MANUAL_REVIEW',10,'external outcome unknown')");
        }

        CountDownLatch ready = new CountDownLatch(2), go = new CountDownLatch(1);
        AtomicInteger resolved = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit((Callable<Void>) () -> { resolveManualJob(job, payment, admin, "RETRY_RECONCILIATION", ready, go, resolved); return null; });
            var b = pool.submit((Callable<Void>) () -> { resolveManualJob(job, payment, admin, "CONFIRM_NO_CHARGE_AND_CLOSE", ready, go, resolved); return null; });
            ready.await(); go.countDown(); a.get(); b.get();
        } finally { pool.shutdownNow(); }

        assertEquals(1, resolved.get());
        try (Connection c = connection(); Statement s = c.createStatement();
             var rs = s.executeQuery("SELECT j.status,(SELECT count(*) FROM payment_processing_job_reviews r WHERE r.job_id=j.id) " +
                     "FROM payment_processing_jobs j WHERE j.id='" + job + "'")) {
            assertTrue(rs.next());
            assertTrue("PROCESSING_UNKNOWN".equals(rs.getString(1)) || "FAILED".equals(rs.getString(1)));
            assertEquals(1, rs.getInt(2));
        }
    }

    private void resolveManualJob(UUID job, UUID payment, UUID admin, String action,
                                  CountDownLatch ready, CountDownLatch go, AtomicInteger resolved) throws Exception {
        try (Connection c = connection()) {
            c.setAutoCommit(false); ready.countDown(); go.await();
            try (var p = c.prepareStatement("UPDATE payment_processing_jobs SET status=? " +
                    "WHERE id=? AND status='MANUAL_REVIEW'")) {
                p.setString(1, "RETRY_RECONCILIATION".equals(action) ? "PROCESSING_UNKNOWN" : "FAILED");
                p.setObject(2, job);
                if (p.executeUpdate() == 1) {
                    try (var audit = c.prepareStatement("INSERT INTO payment_processing_job_reviews " +
                            "(id,job_id,payment_id,admin_user_id,action,note) VALUES (?,?,?,?,?,?)")) {
                        audit.setObject(1, UUID.randomUUID()); audit.setObject(2, job); audit.setObject(3, payment);
                        audit.setObject(4, admin); audit.setString(5, action); audit.setString(6, "PostgreSQL concurrency test decision");
                        audit.executeUpdate();
                    }
                    resolved.incrementAndGet();
                }
            }
            c.commit();
        }
    }

    private void claimExternalCreate(UUID payment, CountDownLatch ready, CountDownLatch go,
                                     AtomicInteger acquired) throws Exception {
        try (Connection c = connection()) {
            c.setAutoCommit(false);
            ready.countDown(); go.await();
            try (var p = c.prepareStatement("UPDATE payments SET external_creation_may_have_started_at = CURRENT_TIMESTAMP " +
                    "WHERE id = ? AND payment_status = 'CREATED' AND external_creation_may_have_started_at IS NULL")) {
                p.setObject(1, payment);
                if (p.executeUpdate() == 1) acquired.incrementAndGet();
            }
            c.commit();
        }
    }

    private void raceTransition(UUID attempt, UUID payment, UUID specialist, UUID client, boolean confirm,
                                CountDownLatch ready, CountDownLatch go) throws Exception {
        try (Connection c = connection()) {
            c.setAutoCommit(false); ready.countDown(); go.await();
            boolean pending;
            try (var p = c.prepareStatement("SELECT status FROM booking_attempts WHERE id=? FOR UPDATE")) {
                p.setObject(1, attempt); try (var rs = p.executeQuery()) { rs.next(); pending = "PENDING_PAYMENT".equals(rs.getString(1)); }
            }
            try (var p = c.prepareStatement("SELECT id FROM payments WHERE id=? FOR UPDATE")) { p.setObject(1, payment); p.executeQuery().close(); }
            try (var p = c.prepareStatement("SELECT id FROM schedule_occupancies WHERE booking_attempt_id=? FOR UPDATE")) { p.setObject(1, attempt); p.executeQuery().close(); }
            if (pending && confirm) {
                UUID session = UUID.randomUUID();
                try (Statement s = c.createStatement()) {
                    s.execute("INSERT INTO sessions(session_id,specialist_id,client_id,start_at,end_at,status) SELECT '" + session + "',specialist_id,client_id,start_at,end_at,'CONFIRMED' FROM booking_attempts WHERE id='" + attempt + "'");
                    s.execute("UPDATE booking_attempts SET status='CONSUMED',session_id='" + session + "' WHERE id='" + attempt + "'");
                    s.execute("UPDATE payments SET session_id='" + session + "',booking_attempt_id=NULL,payment_status='PAID' WHERE id='" + payment + "'");
                    s.execute("UPDATE schedule_occupancies SET status='CONFIRMED',booking_attempt_id=NULL,session_id='" + session + "' WHERE booking_attempt_id='" + attempt + "'");
                }
            } else if (pending) {
                try (Statement s = c.createStatement()) {
                    s.execute("UPDATE booking_attempts SET status='EXPIRED' WHERE id='" + attempt + "'");
                    s.execute("UPDATE payments SET payment_status='CANCELLED' WHERE id='" + payment + "'");
                    s.execute("UPDATE schedule_occupancies SET status='EXPIRED' WHERE booking_attempt_id='" + attempt + "'");
                }
            }
            c.commit();
        }
    }

    private void insertOccupancy(CountDownLatch start, UUID specialist, UUID attempt, AtomicInteger succeeded) {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            start.await();
            statement.execute("INSERT INTO schedule_occupancies(id,specialist_id,start_at,end_at,status,booking_attempt_id) " +
                    "SELECT gen_random_uuid(), specialist_id, start_at, end_at, 'RESERVED', id FROM booking_attempts WHERE id='" + attempt + "'");
            succeeded.incrementAndGet();
        } catch (Exception ignored) { }
    }

    private void insertUser(UUID id, String role) throws SQLException {
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users(user_id,cpf,email,name,password,role,status,telephone) VALUES ('" + id + "','" + id + "','" + id + "@test.local','Test','x','" + role + "','ACTIVE','0')");
        }
    }

    private void insertAttempt(UUID id, UUID client, UUID specialist, String start, String end) throws SQLException {
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO booking_attempts(id,client_id,specialist_id,start_at,end_at,status,expires_at,idempotency_key,request_hash) VALUES ('" + id + "','" + client + "','" + specialist + "','2027-01-01 " + start + "','2027-01-01 " + end + "','PENDING_PAYMENT',now() + interval '15 minutes','" + UUID.randomUUID() + "','hash')");
        }
    }

    private void insertSession(UUID id, UUID specialist, UUID client, String start, String end) throws SQLException {
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO sessions(session_id,specialist_id,client_id,start_at,end_at,status) VALUES ('" + id + "','" + specialist + "','" + client + "','2027-01-01 " + start + "','2027-01-01 " + end + "','CONFIRMED')");
        }
    }

    private void insertConfirmedOccupancy(UUID session, UUID specialist) throws SQLException {
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO schedule_occupancies(id,specialist_id,start_at,end_at,status,session_id) " +
                    "SELECT gen_random_uuid(), specialist_id, start_at, end_at, 'CONFIRMED', session_id FROM sessions WHERE session_id='" + session + "'");
        }
    }

    private void insertReservedOccupancy(UUID attempt, UUID specialist) throws SQLException {
        try (Connection c = connection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO schedule_occupancies(id,specialist_id,start_at,end_at,status,booking_attempt_id) " +
                    "SELECT gen_random_uuid(), specialist_id, start_at, end_at, 'RESERVED', id FROM booking_attempts WHERE id='" + attempt + "'");
        }
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
    }
}
