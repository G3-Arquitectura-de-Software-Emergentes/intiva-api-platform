package com.resolum.intiva.platform.communications;

import com.resolum.intiva.platform.communications.domain.model.aggregates.Notification;
import com.resolum.intiva.platform.communications.domain.model.valueobject.*;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "INTIVA_TEST_DB", matches = "jdbc:postgresql://127\\.0\\.0\\.1:15432/intiva_test")
class NotificationReadPersistenceTest {
    @Test void readStatusSurvivesClosingAndReloadingJpaSessions() {
        var configuration = new Configuration().addAnnotatedClass(Notification.class);
        configuration.setProperty("hibernate.connection.url", System.getenv("INTIVA_TEST_DB"));
        configuration.setProperty("hibernate.connection.username", "intiva_test");
        configuration.setProperty("hibernate.connection.password", "");
        configuration.setProperty("hibernate.hbm2ddl.auto", "create-drop");
        try (var factory = configuration.buildSessionFactory()) {
            Long id;
            try (var session = factory.openSession()) {
                var tx = session.beginTransaction();
                var notice = new Notification(42L, NotificationType.PAYMENT_DUE_SOON,
                        NotificationSource.PAYMENT_REMINDER, 1L, "Pago", "Aviso de prueba");
                ReflectionTestUtils.setField(notice, "updatedAt", Instant.now());
                session.persist(notice);
                tx.commit();
                id = notice.getId();
            }
            try (var session = factory.openSession()) {
                var tx = session.beginTransaction();
                session.find(Notification.class, id).markAsRead();
                tx.commit();
            }
            try (var session = factory.openSession()) {
                assertEquals(NotificationStatus.READ, session.find(Notification.class, id).getStatus());
            }
        }
    }
}
