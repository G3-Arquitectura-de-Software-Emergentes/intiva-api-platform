package com.resolum.intiva.platform.communications.interfaces.rest.controllers;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.resolum.intiva.platform.communications.domain.model.aggregates.PlanPushReceipt;
import com.resolum.intiva.platform.communications.infrastructure.persistence.jpa.repositories.NotificationDeviceRepository;
import com.resolum.intiva.platform.communications.infrastructure.persistence.jpa.repositories.PlanPushReceiptRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Internal bridge to the device registrations and Firebase configuration owned by the legacy backend.
 * Communications retains and retries the durable notice until this endpoint confirms delivery.
 */
@RestController
@RequestMapping("/internal/plan-push")
public class PlanPushController {
    private final NotificationDeviceRepository devices;
    private final PlanPushReceiptRepository receipts;
    private final ObjectProvider<FirebaseApp> firebase;
    private final String key;

    public PlanPushController(NotificationDeviceRepository devices, PlanPushReceiptRepository receipts,
                              ObjectProvider<FirebaseApp> firebase,
                              @Value("${intiva.plan-tracking.service-key:}") String key) {
        this.devices = devices;
        this.receipts = receipts;
        this.firebase = firebase;
        this.key = key;
    }

    public record Push(UUID eventId, UUID planId, long ownerId, String message) {}

    @PostMapping
    public Map<String, String> send(@RequestHeader("X-Intiva-Service-Key") String supplied,
                                    @RequestBody Push push) throws Exception {
        if (key.length() < 24 || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (push.eventId() == null || push.planId() == null || push.ownerId() <= 0 ||
                push.message() == null || push.message().isBlank() || push.message().length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var app = firebase.getIfAvailable();
        if (app == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Firebase push is not configured.");
        }
        var targets = devices.findByUserIdAndActiveTrueOrderByUpdatedAtDesc(push.ownerId());
        if (targets.isEmpty()) return Map.of("status", "NO_DEVICES");

        for (var device : targets) {
            String tokenHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(device.getDeviceToken().getBytes(StandardCharsets.UTF_8)));
            String receiptId = push.eventId() + ":" + tokenHash;
            if (receipts.existsById(receiptId)) continue;
            var message = Message.builder().setToken(device.getDeviceToken())
                .setNotification(Notification.builder().setTitle("Intiva · Plan mensual").setBody(push.message()).build())
                .setAndroidConfig(AndroidConfig.builder()
                    .setNotification(AndroidNotification.builder().setTag(push.eventId().toString()).build()).build())
                .putData("eventId", push.eventId().toString())
                .putData("planId", push.planId().toString())
                .putData("type", "PLAN_NOTICE")
                .putData("source", "MONTHLY_PLAN")
                .putData("sourceId", push.planId().toString())
                .putData("recipientUserId", Long.toString(push.ownerId()))
                .build();
            try {
                FirebaseMessaging.getInstance(app).send(message);
            } catch (FirebaseMessagingException exception) {
                var errorCode = exception.getMessagingErrorCode();
                if (errorCode != MessagingErrorCode.UNREGISTERED && errorCode != MessagingErrorCode.SENDER_ID_MISMATCH) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Firebase delivery will retry.");
                }
                device.deactivate();
                devices.save(device);
            }
            // Each receipt commits independently, preserving successful devices if a later device fails.
            receipts.saveAndFlush(new PlanPushReceipt(receiptId));
        }
        return Map.of("status", "SENT");
    }
}
