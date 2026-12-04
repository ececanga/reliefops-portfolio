package com.example.reliefops.requests;

public enum RequestStatus {
    OPEN, IN_PROGRESS, FULFILLED, CANCELLED;

    public boolean canTransitionTo(RequestStatus next) {
        if (this == next) {
            return true;
        }
        return switch (this) {
            case OPEN -> next == IN_PROGRESS || next == CANCELLED;
            case IN_PROGRESS -> next == FULFILLED || next == CANCELLED;
            case FULFILLED, CANCELLED -> false;
        };
    }
}
