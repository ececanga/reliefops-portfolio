package com.example.reliefops.requests;

import com.example.reliefops.incidents.IncidentService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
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

    public ReliefRequestPage list(RequestStatus status, UUID incidentId, Urgency urgency, String q, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        if (incidentId != null) {
            incidents.requireExists(incidentId);
        }
        var requests = repository.findAll((root, query, builder) -> {
            var filters = new ArrayList<Predicate>();
            if (status != null) filters.add(builder.equal(root.get("status"), status));
            if (incidentId != null) filters.add(builder.equal(root.get("incidentId"), incidentId));
            if (urgency != null) filters.add(builder.equal(root.get("urgency"), urgency));
            if (q != null && !q.isBlank()) {
                // Treat LIKE wildcards as literal search text, not a request for every row.
                String pattern = "%" + q.strip()
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                // Let PostgreSQL lowercase both sides consistently, including Turkish place names.
                var search = builder.lower(builder.literal(pattern));
                filters.add(builder.or(
                        builder.like(builder.lower(root.get("description")), search, '\\'),
                        builder.like(builder.lower(root.get("location")), search, '\\')));
            }
            return builder.and(filters.toArray(Predicate[]::new));
        }, pageable);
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
