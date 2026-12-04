package com.example.reliefops.requests;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReliefRequestTest {
    @Test
    void newRequestsAreOpenAndNormalizeSurroundingWhitespace() {
        var request = new ReliefRequest("  Drinking water  ", "  Hatay  ", Urgency.CRITICAL, null);

        assertThat(request.getDescription()).isEqualTo("Drinking water");
        assertThat(request.getLocation()).isEqualTo("Hatay");
        assertThat(request.getStatus()).isEqualTo(RequestStatus.OPEN);
        assertThat(request.getUpdatedAt()).isEqualTo(request.getCreatedAt());
    }

    @Test
    void requestCanProgressToFulfillment() {
        var request = new ReliefRequest("Water", "Hatay", Urgency.HIGH, null);

        request.transitionTo(RequestStatus.IN_PROGRESS);
        request.transitionTo(RequestStatus.FULFILLED);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.FULFILLED);
        assertThat(request.getUpdatedAt()).isAfterOrEqualTo(request.getCreatedAt());
    }

    @ParameterizedTest
    @CsvSource({"OPEN,CANCELLED", "OPEN,IN_PROGRESS", "IN_PROGRESS,CANCELLED", "IN_PROGRESS,FULFILLED"})
    void permitsDocumentedTransitions(RequestStatus current, RequestStatus next) {
        assertThat(current.canTransitionTo(next)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"OPEN,FULFILLED", "IN_PROGRESS,OPEN", "FULFILLED,OPEN", "FULFILLED,IN_PROGRESS",
            "FULFILLED,CANCELLED", "CANCELLED,OPEN", "CANCELLED,IN_PROGRESS", "CANCELLED,FULFILLED"})
    void rejectsUndocumentedTransitions(RequestStatus current, RequestStatus next) {
        assertThat(current.canTransitionTo(next)).isFalse();
    }

    @Test
    void rejectedTransitionLeavesTheRequestUnchanged() {
        var request = new ReliefRequest("Water", "Hatay", Urgency.HIGH, null);
        var timestamp = request.getUpdatedAt();

        assertThatThrownBy(() -> request.transitionTo(RequestStatus.FULFILLED))
                .isInstanceOf(InvalidStatusTransitionException.class);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.OPEN);
        assertThat(request.getUpdatedAt()).isEqualTo(timestamp);
    }

    @ParameterizedTest
    @EnumSource(RequestStatus.class)
    void repeatingAStatusIsAllowed(RequestStatus status) {
        assertThat(status.canTransitionTo(status)).isTrue();
    }

    @Test
    void repeatingAStatusDoesNotChangeItsTimestamp() {
        var request = new ReliefRequest("Water", "Hatay", Urgency.HIGH, null);
        var timestamp = request.getUpdatedAt();

        request.transitionTo(RequestStatus.OPEN);

        assertThat(request.getUpdatedAt()).isEqualTo(timestamp);
    }
}
