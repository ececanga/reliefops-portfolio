package com.example.reliefops.incidents;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Public incident module API; entities and repositories stay inside this package. */
@Service
@Transactional(readOnly = true)
public class IncidentService {
    private final IncidentRepository repository;

    public IncidentService(IncidentRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public IncidentResponse create(CreateIncident input) {
        return IncidentResponse.from(repository.save(new Incident(input.title(), input.location())));
    }

    public IncidentResponse get(UUID id) {
        return IncidentResponse.from(repository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id)));
    }

    public IncidentPage list(int page, int size) {
        var result = repository.findAll(PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new IncidentPage(result.map(IncidentResponse::from).getContent(), result.getNumber(),
                result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public void requireExists(UUID id) {
        if (!repository.existsById(id)) {
            throw new IncidentNotFoundException(id);
        }
    }
}
