package com.resolum.intiva.platform.communications.interfaces.rest.controllers;

import com.resolum.intiva.platform.communications.application.internal.commandservices.NotificationCommandServiceImpl;
import com.resolum.intiva.platform.communications.application.internal.queryservices.NotificationQueryServiceImpl;
import com.resolum.intiva.platform.communications.domain.model.aggregates.Notification;
import com.resolum.intiva.platform.communications.domain.model.valueobject.*;
import com.resolum.intiva.platform.communications.infrastructure.persistence.jpa.repositories.NotificationRepository;
import com.resolum.intiva.platform.iam.domain.model.aggregates.User;
import com.resolum.intiva.platform.iam.infrastructure.persistence.jpa.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationReadControllerTest {
    private final NotificationRepository notices = mock(NotificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private MockMvc mvc;
    private Notification notice;

    @BeforeEach void setUp() {
        var owner = mock(User.class);
        when(owner.getId()).thenReturn(42L);
        when(users.findUserByEmail_Email("owner@example.com")).thenReturn(Optional.of(owner));
        notice = new Notification(42L, NotificationType.PAYMENT_DUE_SOON,
                NotificationSource.PAYMENT_REMINDER, 1L, "Pago", "Recordatorio de prueba");
        when(notices.findById(7L)).thenReturn(Optional.of(notice));
        when(notices.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        mvc = MockMvcBuilders.standaloneSetup(new NotificationsController(
                new NotificationQueryServiceImpl(notices),
                new NotificationCommandServiceImpl(notices, null, null), users)).build();
    }

    @Test void recipientCanPersistReadAndRepeatTheRequest() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(patch("/api/v1/notifications/7/read").principal(() -> "owner@example.com"))
                    .andExpect(status().isNoContent());
        }
        assertEquals(NotificationStatus.READ, notice.getStatus());
        verify(notices, times(2)).save(notice);
    }

    @Test void anotherRecipientCannotChangeReadStatus() throws Exception {
        var other = mock(User.class);
        when(other.getId()).thenReturn(99L);
        when(users.findUserByEmail_Email("other@example.com")).thenReturn(Optional.of(other));
        mvc.perform(patch("/api/v1/notifications/7/read").principal(() -> "other@example.com"))
                .andExpect(status().isNotFound());
        assertEquals(NotificationStatus.UNREAD, notice.getStatus());
        verify(notices, never()).save(any());
    }

    @Test void missingNotificationReturnsNotFound() throws Exception {
        mvc.perform(patch("/api/v1/notifications/8/read").principal(() -> "owner@example.com"))
                .andExpect(status().isNotFound());
        verify(notices, never()).save(any());
    }

    @Test void anonymousRequestCannotChangeStatus() throws Exception {
        mvc.perform(patch("/api/v1/notifications/7/read")).andExpect(status().isUnauthorized());
        verifyNoInteractions(notices);
    }

    @Test void principalWithoutAnAccountIsRejected() throws Exception {
        mvc.perform(patch("/api/v1/notifications/7/read").principal(() -> "deleted@example.com"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(notices);
    }
}
