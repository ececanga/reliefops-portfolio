package com.example.reliefops.requests;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

interface ReliefRequestRepository extends JpaRepository<ReliefRequest, UUID>, JpaSpecificationExecutor<ReliefRequest> { }
