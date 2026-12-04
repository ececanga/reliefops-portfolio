package com.example.reliefops.requests;

import java.time.Instant;
import java.util.UUID;

public record ReliefRequestResponse(
        UUID id,
        String description,
        String location,
        Urgency urgency,
        RequestStatus status,
        Instant createdAt,
        Instant updatedAt,
        UUID incidentId
) {
    static ReliefRequestResponse from(ReliefRequest request) {
        return new ReliefRequestResponse(request.getId(), request.getDescription(), request.getLocation(),
                request.getUrgency(), request.getStatus(), request.getCreatedAt(), request.getUpdatedAt(), request.getIncidentId());
    }
}
