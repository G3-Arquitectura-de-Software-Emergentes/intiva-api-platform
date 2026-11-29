package com.resolum.intiva.poc;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@Component
@Profile("communications")
@ConditionalOnProperty(name = "intiva.plan-push.enabled", havingValue = "true")
class PlanPushPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(PlanPushPublisher.class);
    private final JdbcTemplate db;
    private final RestClient legacy;
    private final String key;

    PlanPushPublisher(JdbcTemplate db, @Value("${intiva.legacy}") String url,
                      @Value("${intiva.service-key}") String key) {
        this.db = db;
        this.legacy = LegacyClient.client(url);
        this.key = key;
    }

    record Push(UUID eventId, UUID planId, long ownerId, String message) {}

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publish() {
        var pending = db.query("""
            select event_id,plan_id,owner_id,message from plan_notices
            where push_sent_at is null and push_next_attempt <= now()
            order by push_next_attempt,created_at limit 1 for update skip locked
            """, (rs, row) -> new Push(rs.getObject("event_id", UUID.class),
                rs.getObject("plan_id", UUID.class), rs.getLong("owner_id"), rs.getString("message")));
        for (var push : pending) {
            try {
                var response = legacy.post().uri("/internal/plan-push").header("X-Intiva-Service-Key", key)
                    .body(push).retrieve().body(JsonNode.class);
                if (response != null && "SENT".equals(response.path("status").asText())) {
                    db.update("update plan_notices set push_sent_at=now() where event_id=?", push.eventId());
                    continue;
                }
            } catch (RuntimeException exception) {
                LOG.warn("Plan push will retry. eventId={}, error={}", push.eventId(), exception.getClass().getSimpleName());
            }
            db.update("""
                update plan_notices set push_attempts=push_attempts+1,
                    push_next_attempt=now()+interval '60 seconds' where event_id=?
                """, push.eventId());
        }
    }
}
