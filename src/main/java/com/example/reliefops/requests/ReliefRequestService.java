package com.example.reliefops.requests;

import com.example.reliefops.incidents.IncidentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ReliefRequestService {
    private final ReliefRequestRepository repository;
    private final IncidentService incidents;

    public ReliefRequestService(ReliefRequestRepository repository, IncidentService incidents) {
        this.repository = repository;
        this.incidents = incidents;
    }

    @Transactional
    public ReliefRequestResponse create(CreateReliefRequest input) {
        if (input.incidentId() != null) {
            incidents.requireExists(input.incidentId());
        }
        return ReliefRequestResponse.from(repository.save(
                new ReliefRequest(input.description(), input.location(), input.urgency(), input.incidentId())));
    }

    public ReliefRequestResponse get(UUID id) {
        return ReliefRequestResponse.from(find(id));
    }

    public ReliefRequestPage list(RequestStatus status, UUID incidentId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<ReliefRequest> requests;
        if (incidentId != null) {
            incidents.requireExists(incidentId);
            requests = status == null ? repository.findByIncidentId(incidentId, pageable)
                    : repository.findByIncidentIdAndStatus(incidentId, status, pageable);
        } else {
            requests = status == null ? repository.findAll(pageable) : repository.findByStatus(status, pageable);
        }
        return new ReliefRequestPage(requests.map(ReliefRequestResponse::from).getContent(),
                requests.getNumber(), requests.getSize(), requests.getTotalElements(), requests.getTotalPages());
    }

    @Transactional
    public ReliefRequestResponse updateStatus(UUID id, UpdateRequestStatus input) {
        ReliefRequest request = find(id);
        request.transitionTo(input.status());
        // JPA dirty checking writes the change at commit; @Version detects overlapping updates.
        return ReliefRequestResponse.from(request);
    }

    private ReliefRequest find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ReliefRequestNotFoundException(id));
    }
}
