package com.resolum.intiva.platform.communications.interfaces.rest.controllers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.resolum.intiva.platform.communications.domain.model.aggregates.NotificationDevice;
import com.resolum.intiva.platform.communications.infrastructure.persistence.jpa.repositories.NotificationDeviceRepository;
import com.resolum.intiva.platform.communications.infrastructure.persistence.jpa.repositories.PlanPushReceiptRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.server.ResponseStatusException;

class PlanPushControllerTest {
    private static final String KEY = "local-test-service-secret-not-for-production";
    private final NotificationDeviceRepository devices = mock(NotificationDeviceRepository.class);
    private final PlanPushReceiptRepository receipts = mock(PlanPushReceiptRepository.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<FirebaseApp> provider = mock(ObjectProvider.class);
    private final PlanPushController controller = new PlanPushController(devices, receipts, provider, KEY);
    private final PlanPushController.Push push = new PlanPushController.Push(UUID.randomUUID(), UUID.randomUUID(), 42, "Límite aplicado");

    @Test
    void rejectsWrongKeyAndRetainsDeliveryWhenFirebaseIsUnavailable() {
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> controller.send("wrong", push)).getStatusCode().value());
        assertEquals(503, assertThrows(ResponseStatusException.class, () -> controller.send(KEY, push)).getStatusCode().value());
        verifyNoInteractions(devices, receipts);
    }

    @Test
    void successfulDeviceIsNotSentAgainAfterConfirmationIsLost() throws Exception {
        var app = mock(FirebaseApp.class);
        var messaging = mock(FirebaseMessaging.class);
        when(provider.getIfAvailable()).thenReturn(app);
        when(devices.findByUserIdAndActiveTrueOrderByUpdatedAtDesc(42L))
            .thenReturn(List.of(new NotificationDevice(42L, "test-token", "ANDROID")));
        when(receipts.existsById(anyString())).thenReturn(false, true);
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(messaging);
            assertEquals("SENT", controller.send(KEY, push).get("status"));
            assertEquals("SENT", controller.send(KEY, push).get("status"));
            verify(messaging, times(1)).send(any(Message.class));
            verify(receipts, times(1)).saveAndFlush(any());
        }
    }

    @ParameterizedTest
    @EnumSource(value = MessagingErrorCode.class, names = {"UNREGISTERED", "SENDER_ID_MISMATCH"})
    void deactivatesAnUnusableTokenAndContinuesToTheNewProjectDevice(MessagingErrorCode errorCode) throws Exception {
        var app = mock(FirebaseApp.class);
        var messaging = mock(FirebaseMessaging.class);
        var device = new NotificationDevice(42L, "expired-token", "ANDROID");
        var currentDevice = new NotificationDevice(42L, "current-project-token", "ANDROID");
        var failure = mock(FirebaseMessagingException.class);
        when(failure.getMessagingErrorCode()).thenReturn(errorCode);
        when(provider.getIfAvailable()).thenReturn(app);
        when(devices.findByUserIdAndActiveTrueOrderByUpdatedAtDesc(42L)).thenReturn(List.of(device, currentDevice));
        when(messaging.send(any(Message.class))).thenThrow(failure).thenReturn("sent-to-current-project");
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(messaging);
            assertEquals("SENT", controller.send(KEY, push).get("status"));
            assertFalse(device.getActive());
            assertTrue(currentDevice.getActive());
            verify(devices).save(device);
            verify(devices, never()).save(currentDevice);
            verify(messaging, times(2)).send(any(Message.class));
            verify(receipts, times(2)).saveAndFlush(any());
        }
    }

    @Test
    void keepsTheDeviceActiveAndRetriesWhenFirebaseIsTemporarilyUnavailable() throws Exception {
        var app = mock(FirebaseApp.class);
        var messaging = mock(FirebaseMessaging.class);
        var device = new NotificationDevice(42L, "current-project-token", "ANDROID");
        var failure = mock(FirebaseMessagingException.class);
        when(failure.getMessagingErrorCode()).thenReturn(MessagingErrorCode.UNAVAILABLE);
        when(provider.getIfAvailable()).thenReturn(app);
        when(devices.findByUserIdAndActiveTrueOrderByUpdatedAtDesc(42L)).thenReturn(List.of(device));
        when(messaging.send(any(Message.class))).thenThrow(failure);
        try (var factory = mockStatic(FirebaseMessaging.class)) {
            factory.when(() -> FirebaseMessaging.getInstance(app)).thenReturn(messaging);
            assertEquals(503, assertThrows(ResponseStatusException.class, () -> controller.send(KEY, push)).getStatusCode().value());
            assertTrue(device.getActive());
            verify(devices, never()).save(any());
            verify(receipts, never()).saveAndFlush(any());
        }
    }
}
