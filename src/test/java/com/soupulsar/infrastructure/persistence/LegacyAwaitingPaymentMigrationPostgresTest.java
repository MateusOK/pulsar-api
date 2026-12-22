package com.soupulsar.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LegacyAwaitingPaymentMigrationPostgresTest {
    private static final String JDBC_URL = System.getenv("TEST_PG_JDBC_URL");
    private static final String DB_USER = System.getenv().getOrDefault("TEST_PG_USER", "postgres");
    private static final String DB_PASSWORD = System.getenv().getOrDefault("TEST_PG_PASSWORD", "test");

    @Test
    void migratesLegacyAwaitingSessionsIntoConfirmedOrReservedOccupancy() throws Exception {
        assumeTrue(JDBC_URL != null, "Set TEST_PG_JDBC_URL to run PostgreSQL integration test");
        String database = "legacy_migration_" + UUID.randomUUID().toString().replace("-", "");
        try {
            try (Connection c = connection(null); Statement s = c.createStatement()) {
                s.execute("CREATE DATABASE " + database);
            }
            flyway(database, "11").migrate();

            UUID specialist = UUID.randomUUID();
            UUID paidClient = UUID.randomUUID();
            UUID pendingClient = UUID.randomUUID();
            UUID expiredClient = UUID.randomUUID();
            UUID paidSession = UUID.randomUUID();
            UUID pendingSession = UUID.randomUUID();
            UUID expiredSession = UUID.randomUUID();
            UUID paidPayment = UUID.randomUUID();
            UUID pendingPayment = UUID.randomUUID();
            UUID expiredPayment = UUID.randomUUID();

            try (Connection c = connection(database)) {
                insertUser(c, specialist, "SPECIALIST");
                insertUser(c, paidClient, "CLIENT");
                insertUser(c, pendingClient, "CLIENT");
                insertUser(c, expiredClient, "CLIENT");
                insertSession(c, paidSession, specialist, paidClient, "2027-01-05 10:00", "2027-01-05 11:00");
                insertSession(c, pendingSession, specialist, pendingClient, "2027-01-06 10:00", "2027-01-06 11:00");
                insertSession(c, expiredSession, specialist, expiredClient, "2026-12-20 10:00", "2026-12-20 11:00");
                insertPayment(c, paidPayment, paidClient, specialist, paidSession, "PAID", "asaas-paid");
                insertPayment(c, pendingPayment, pendingClient, specialist, pendingSession, "PENDING", "asaas-pending");
                insertPayment(c, expiredPayment, expiredClient, specialist, expiredSession, "PENDING", "asaas-expired");
            }

            flyway(database, null).migrate();

            try (Connection c = connection(database)) {
                assertEquals("CONFIRMED", scalar(c, "SELECT status FROM sessions WHERE session_id=?", paidSession));
                assertEquals("CANCELLED", scalar(c, "SELECT status FROM sessions WHERE session_id=?", pendingSession));
                assertEquals("CANCELLED", scalar(c, "SELECT status FROM sessions WHERE session_id=?", expiredSession));
                assertEquals(1, number(c, "SELECT count(*) FROM schedule_occupancies WHERE session_id=? AND status='CONFIRMED'", paidSession));

                UUID pendingAttempt = uuid(c, "SELECT booking_attempt_id FROM payments WHERE id=?", pendingPayment);
                assertNotNull(pendingAttempt);
                assertEquals("PENDING_PAYMENT", scalar(c, "SELECT status FROM booking_attempts WHERE id=?", pendingAttempt));
                assertEquals(1, number(c, "SELECT count(*) FROM schedule_occupancies WHERE booking_attempt_id=? AND status='RESERVED'", pendingAttempt));
                Instant expiry = instant(c, "SELECT expires_at FROM booking_attempts WHERE id=?", pendingAttempt);
                assertTrue(expiry.isAfter(Instant.now()));
                assertTrue(expiry.isBefore(Instant.now().plusSeconds(16 * 60L)));
                assertEquals("PENDING", scalar(c, "SELECT payment_status FROM payments WHERE id=?", pendingPayment));

                UUID expiredAttempt = uuid(c, "SELECT booking_attempt_id FROM payments WHERE id=?", expiredPayment);
                assertEquals("CANCELLED", scalar(c, "SELECT status FROM booking_attempts WHERE id=?", expiredAttempt));
                assertEquals("CANCELLED", scalar(c, "SELECT payment_status FROM payments WHERE id=?", expiredPayment));
                assertEquals(1, number(c, "SELECT count(*) FROM payment_compensation_jobs WHERE payment_id=?", expiredPayment));
            }
        } finally {
            try (Connection c = connection(null); Statement s = c.createStatement()) {
                s.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
            }
        }
    }

    private static Flyway flyway(String database, String target) {
        var config = Flyway.configure().dataSource(databaseUrl(database), DB_USER, DB_PASSWORD)
                .locations("classpath:db/migration");
        if (target != null) config.target(target);
        return config.load();
    }

    private static Connection connection(String database) throws Exception {
        return DriverManager.getConnection(database == null ? JDBC_URL : databaseUrl(database), DB_USER, DB_PASSWORD);
    }

    private static String databaseUrl(String database) {
        return JDBC_URL.replaceFirst("/[^/?]+(?=\\?|$)", "/" + database);
    }

    private static void insertUser(Connection c, UUID id, String role) throws Exception {
        try (var p = c.prepareStatement("INSERT INTO users(user_id,cpf,email,name,password,role,status,telephone) VALUES (?,?,?,?,?,?,?,?)")) {
            p.setObject(1, id); p.setString(2, id.toString()); p.setString(3, id + "@test.local");
            p.setString(4, "Test"); p.setString(5, "x"); p.setString(6, role); p.setString(7, "ACTIVE"); p.setString(8, "0");
            p.executeUpdate();
        }
    }

    private static void insertSession(Connection c, UUID session, UUID specialist, UUID client,
                                      String start, String end) throws Exception {
        try (var p = c.prepareStatement("INSERT INTO sessions(session_id,specialist_id,client_id,start_at,end_at,status) VALUES (?,?,?,?::timestamp,?::timestamp,'AWAITING_PAYMENT')")) {
            p.setObject(1, session); p.setObject(2, specialist); p.setObject(3, client); p.setString(4, start); p.setString(5, end);
            p.executeUpdate();
        }
    }

    private static void insertPayment(Connection c, UUID payment, UUID client, UUID specialist, UUID session,
                                      String status, String externalId) throws Exception {
        try (var p = c.prepareStatement("INSERT INTO payments(id,client_id,specialist_id,session_id,payment_method,payment_status,external_payment_id) VALUES (?,?,?,?,'PIX',?,?)")) {
            p.setObject(1, payment); p.setObject(2, client); p.setObject(3, specialist); p.setObject(4, session);
            p.setString(5, status); p.setString(6, externalId); p.executeUpdate();
        }
    }

    private static String scalar(Connection c, String sql, UUID id) throws Exception {
        try (var p = c.prepareStatement(sql)) { p.setObject(1, id); try (ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : null; } }
    }

    private static UUID uuid(Connection c, String sql, UUID id) throws Exception {
        try (var p = c.prepareStatement(sql)) { p.setObject(1, id); try (ResultSet r = p.executeQuery()) { return r.next() ? r.getObject(1, UUID.class) : null; } }
    }

    private static int number(Connection c, String sql, UUID id) throws Exception {
        try (var p = c.prepareStatement(sql)) { p.setObject(1, id); try (ResultSet r = p.executeQuery()) { r.next(); return r.getInt(1); } }
    }

    private static Instant instant(Connection c, String sql, UUID id) throws Exception {
        try (var p = c.prepareStatement(sql)) { p.setObject(1, id); try (ResultSet r = p.executeQuery()) { r.next(); return r.getTimestamp(1).toInstant(); } }
    }
}
