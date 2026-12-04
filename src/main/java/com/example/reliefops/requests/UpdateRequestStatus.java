package com.example.reliefops.requests;

import jakarta.validation.constraints.NotNull;

public record UpdateRequestStatus(@NotNull RequestStatus status) { }
