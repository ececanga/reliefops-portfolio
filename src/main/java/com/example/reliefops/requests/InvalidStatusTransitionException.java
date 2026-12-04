package com.example.reliefops.requests;

public class InvalidStatusTransitionException extends RuntimeException {
    public InvalidStatusTransitionException(RequestStatus current, RequestStatus next) {
        super("Cannot change request status from " + current + " to " + next + ".");
    }
}
