package com.resolum.intiva.poc;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@EnabledIfEnvironmentVariable(named = "INTIVA_TEST_DB", matches = ".+")
class PlanPushDeliveryTest {
    @Test
    void failedPushRemainsPendingAndRetriesWithoutCreatingAnotherNotice() throws Exception {
        var source = new DriverManagerDataSource(System.getenv("INTIVA_TEST_DB"),
            System.getenv().getOrDefault("INTIVA_TEST_DB_USER", "intiva_test"),
            System.getenv().getOrDefault("INTIVA_TEST_DB_PASSWORD", ""));
        new ResourceDatabasePopulator(new ClassPathResource("communications.sql")).execute(source);
        var db = new JdbcTemplate(source);
        db.update("update plan_notices set push_sent_at=now() where push_sent_at is null");
        var id = UUID.randomUUID();
        db.update("insert into plan_notices(event_id,plan_id,owner_id,message) values(?,?,1,?)",
            id, UUID.randomUUID(), "Recordatorio de prueba");
        var requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/plan-push", exchange -> {
            try {
                byte[] response = "{\"status\":\"SENT\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                int code = requests.incrementAndGet() == 1 ? 503 : 200;
                exchange.sendResponseHeaders(code, response.length);
                exchange.getResponseBody().write(response);
            } finally { exchange.close(); }
        });
        server.start();
        try {
            var publisher = new PlanPushPublisher(db, "http://127.0.0.1:" + server.getAddress().getPort(),
                "local-test-service-secret-not-for-production");
            publisher.publish();
            assertNull(db.queryForObject("select push_sent_at from plan_notices where event_id=?", Object.class, id));
            assertEquals(1, db.queryForObject("select push_attempts from plan_notices where event_id=?", Integer.class, id));
            publisher.publish();
            assertEquals(1, requests.get());
            db.update("update plan_notices set push_next_attempt=now() where event_id=?", id);
            publisher.publish();
            publisher.publish();
            assertEquals(2, requests.get());
            assertNotNull(db.queryForObject("select push_sent_at from plan_notices where event_id=?", Object.class, id));
            assertEquals(1, db.queryForObject("select count(*) from plan_notices where event_id=?", Integer.class, id));
        } finally { server.stop(0); }
    }
}
