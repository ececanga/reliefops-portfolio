package com.example.reliefops.incidents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface IncidentRepository extends JpaRepository<Incident, UUID> { }
