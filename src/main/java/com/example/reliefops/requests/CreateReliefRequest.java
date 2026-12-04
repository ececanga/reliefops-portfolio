package com.example.reliefops.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateReliefRequest(
        @NotBlank @Size(max = 2000) String description,
        @NotBlank @Size(max = 255) String location,
        @NotNull Urgency urgency,
        UUID incidentId
) { }
