package com.example.reliefops.requests;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface ReliefRequestRepository extends JpaRepository<ReliefRequest, UUID> {
    Page<ReliefRequest> findByStatus(RequestStatus status, Pageable pageable);
    Page<ReliefRequest> findByIncidentId(UUID incidentId, Pageable pageable);
    Page<ReliefRequest> findByIncidentIdAndStatus(UUID incidentId, RequestStatus status, Pageable pageable);
}
