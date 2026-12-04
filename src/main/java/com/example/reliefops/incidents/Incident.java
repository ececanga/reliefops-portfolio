package com.example.reliefops.incidents;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "incidents")
class Incident {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 255)
    private String location;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Incident() {
        // Required by JPA.
    }

    Incident(String title, String location) {
        this.title = title.strip();
        this.location = location.strip();
        this.createdAt = Instant.now();
    }

    UUID getId() { return id; }
    String getTitle() { return title; }
    String getLocation() { return location; }
    Instant getCreatedAt() { return createdAt; }
}
