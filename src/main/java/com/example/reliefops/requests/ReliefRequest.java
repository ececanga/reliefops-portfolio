package com.example.reliefops.requests;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "relief_requests")
public class ReliefRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(nullable = false, length = 255)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Urgency urgency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status;

    // Cross-module reference by ID: the incidents module owns the Incident entity.
    @Column(name = "incident_id")
    private UUID incidentId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected ReliefRequest() {
        // Required by JPA.
    }

    ReliefRequest(String description, String location, Urgency urgency, UUID incidentId) {
        this.description = description.strip();
        this.location = location.strip();
        this.urgency = Objects.requireNonNull(urgency);
        this.incidentId = incidentId;
        this.status = RequestStatus.OPEN;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void transitionTo(RequestStatus next) {
        Objects.requireNonNull(next);
        if (!status.canTransitionTo(next)) {
            throw new InvalidStatusTransitionException(status, next);
        }
        if (status != next) {
            status = next;
            updatedAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public Urgency getUrgency() { return urgency; }
    public RequestStatus getStatus() { return status; }
    public UUID getIncidentId() { return incidentId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
