package com.resolum.intiva.platform.communications.interfaces.rest.controllers;

import com.resolum.intiva.platform.communications.domain.model.queries.GetNotificationsByRecipientUserIdQuery;
import com.resolum.intiva.platform.communications.domain.model.queries.GetUnreadNotificationsByRecipientUserIdQuery;
import com.resolum.intiva.platform.communications.domain.services.NotificationQueryService;
import com.resolum.intiva.platform.communications.domain.services.NotificationCommandService;
import com.resolum.intiva.platform.communications.domain.model.commands.MarkNotificationAsReadCommand;
import com.resolum.intiva.platform.communications.domain.model.queries.GetNotificationByIdQuery;
import com.resolum.intiva.platform.iam.infrastructure.persistence.jpa.repositories.UserRepository;
import com.resolum.intiva.platform.communications.interfaces.rest.assemblers.NotificationResourceFromEntityAssembler;
import com.resolum.intiva.platform.communications.interfaces.rest.resources.responses.NotificationResource;
import com.resolum.intiva.platform.shared.interfaces.rest.resource.MessageWrapperResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.security.Principal;

/**
 * REST controller that exposes recipient-scoped notification queries.
 */
@RestController
@RequestMapping(value = "/api/v1/notifications", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Notifications", description = "Endpoints related to user notifications management")
public class NotificationsController {

    /**
     * Query service used to retrieve notifications for one recipient user.
     */
    private final NotificationQueryService notificationQueryService;
    private final NotificationCommandService notificationCommandService;
    private final UserRepository userRepository;

    /**
     * Creates the controller with the query service it needs.
     *
     * @param notificationQueryService notification query service
     */
    public NotificationsController(NotificationQueryService notificationQueryService,
                                   NotificationCommandService notificationCommandService,
                                   UserRepository userRepository) {
        this.notificationQueryService = notificationQueryService;
        this.notificationCommandService = notificationCommandService;
        this.userRepository = userRepository;
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "Mark an owned notification as read",
            description = "Persists READ for the authenticated recipient. Repeating the request is safe.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Read status persisted"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "404", description = "Notification not found for this recipient")
    })
    public ResponseEntity<Void> markNotificationRead(@PathVariable Long notificationId, Principal principal) {
        if (principal == null) return ResponseEntity.status(401).build();
        var recipient = userRepository.findUserByEmail_Email(principal.getName());
        if (recipient.isEmpty()) return ResponseEntity.status(401).build();
        var notification = notificationQueryService.handle(new GetNotificationByIdQuery(notificationId));
        if (notification.isEmpty() || !recipient.get().getId().equals(notification.get().getRecipientUserId())) {
            return ResponseEntity.notFound().build();
        }
        notificationCommandService.handle(new MarkNotificationAsReadCommand(notificationId));
        return ResponseEntity.noContent().build();
    }

    /**
     * Retrieves all persisted notifications of one user.
     *
     * @param userId recipient user identifier
     * @return notifications belonging to the given user
     */
    @GetMapping
    @Operation(
            summary = "Get user notifications",
            description = "Retrieves all persisted in-app notifications of the specified user ordered by creation date."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Notifications retrieved successfully")
    })
    public ResponseEntity<MessageWrapperResponse<List<NotificationResource>>> getNotificationsByUserId(
            @RequestParam Long userId
    ) {
        var notifications = notificationQueryService.handle(new GetNotificationsByRecipientUserIdQuery(userId));
        var resources = notifications.stream()
                .map(NotificationResourceFromEntityAssembler::toResourceFromEntity)
                .toList();

        return ResponseEntity.ok(new MessageWrapperResponse<>(
                notifications.isEmpty()
                        ? "No notifications found for the provided user."
                        : "Notifications retrieved successfully.",
                resources
        ));
    }

    /**
     * Retrieves unread persisted notifications of one user.
     *
     * @param userId recipient user identifier
     * @return unread notifications belonging to the given user
     */
    @GetMapping("/unread")
    @Operation(
            summary = "Get unread user notifications",
            description = "Retrieves unread persisted in-app notifications of the specified user ordered by creation date."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Unread notifications retrieved successfully")
    })
    public ResponseEntity<MessageWrapperResponse<List<NotificationResource>>> getUnreadNotificationsByUserId(
            @RequestParam Long userId
    ) {
        var notifications = notificationQueryService.handle(new GetUnreadNotificationsByRecipientUserIdQuery(userId));
        var resources = notifications.stream()
                .map(NotificationResourceFromEntityAssembler::toResourceFromEntity)
                .toList();

        return ResponseEntity.ok(new MessageWrapperResponse<>(
                notifications.isEmpty()
                        ? "No unread notifications found for the provided user."
                        : "Unread notifications retrieved successfully.",
                resources
        ));
    }
}
