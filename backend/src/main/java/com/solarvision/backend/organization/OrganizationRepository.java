package com.solarvision.backend.organization;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OrganizationRepository extends JpaRepository<Organization, Long> {

    /** The company (one-company system: the oldest organization). */
    Optional<Organization> findFirstByOrderByIdAsc();
}
