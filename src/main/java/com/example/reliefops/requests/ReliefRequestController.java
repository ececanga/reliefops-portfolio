package com.example.reliefops.requests;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/requests")
@Tag(name = "Requests", description = "Create, filter, and progress relief requests")
public class ReliefRequestController {
    private final ReliefRequestService service;

    public ReliefRequestController(ReliefRequestService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create a relief request", description = "Starts OPEN. Omit incidentId to leave it ungrouped.")
    @ApiResponse(responseCode = "201", description = "Request created; Location header contains its URL")
    @ApiResponse(responseCode = "400", description = "Invalid fields or JSON", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Referenced incident not found", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<ReliefRequestResponse> create(@Valid @RequestBody CreateReliefRequest input) {
        ReliefRequestResponse response = service.create(input);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a relief request")
    @ApiResponse(responseCode = "200", description = "Request details")
    @ApiResponse(responseCode = "400", description = "Malformed UUID", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Request not found", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    public ReliefRequestResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping
    @Operation(summary = "List relief requests", description = "Newest first. Combine incidentId, status, and urgency filters. "
            + "q searches description and location, case-insensitively (up to 200 characters; literal substring). "
            + "Page is zero-based; size must be 1–100.")
    @ApiResponse(responseCode = "200", description = "Page of requests matching the filters")
    @ApiResponse(responseCode = "400", description = "Invalid filter or pagination", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Filtered incident not found", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    public ReliefRequestPage list(@RequestParam(required = false) RequestStatus status,
                                 @RequestParam(required = false) UUID incidentId,
                                 @RequestParam(required = false) Urgency urgency,
                                 @RequestParam(required = false) @Size(max = 200) String q,
                                 @RequestParam(defaultValue = "0") @Min(0) int page,
                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, incidentId, urgency, q, page, size);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change request status", description = "OPEN → IN_PROGRESS → FULFILLED; "
            + "OPEN or IN_PROGRESS → CANCELLED. Repeating the current status is a no-op. Terminal states cannot reopen.")
    @ApiResponse(responseCode = "200", description = "Updated request, or unchanged request for a repeated status")
    @ApiResponse(responseCode = "400", description = "Invalid UUID, status, or JSON", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Request not found", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Forbidden transition or concurrent update; retrieve before retrying", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    public ReliefRequestResponse updateStatus(@PathVariable UUID id,
                                             @Valid @RequestBody UpdateRequestStatus input) {
        return service.updateStatus(id, input);
    }
}
