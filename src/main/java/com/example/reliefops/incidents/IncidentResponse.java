package com.example.reliefops.incidents;

import java.time.Instant;
import java.util.UUID;

public record IncidentResponse(UUID id, String title, String location, Instant createdAt) {
    static IncidentResponse from(Incident incident) {
        return new IncidentResponse(incident.getId(), incident.getTitle(), incident.getLocation(), incident.getCreatedAt());
    }
}
