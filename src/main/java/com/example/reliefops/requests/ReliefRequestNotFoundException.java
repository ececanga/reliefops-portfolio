package com.example.reliefops.requests;

import java.util.UUID;

public class ReliefRequestNotFoundException extends RuntimeException {
    public ReliefRequestNotFoundException(UUID id) {
        super("Relief request " + id + " was not found.");
    }
}
