package com.example.reliefops.incidents;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateIncident(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 255) String location
) { }
