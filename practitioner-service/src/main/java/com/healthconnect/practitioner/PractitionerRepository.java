package com.healthconnect.practitioner;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PractitionerRepository extends JpaRepository<Practitioner, Long> {

    List<Practitioner> findBySpecializationIgnoreCaseOrderByNameAsc(String specialization);

    List<Practitioner> findByAvailabilityStatusIgnoreCaseOrderByNameAsc(String availabilityStatus);

    List<Practitioner> findByAvailabilityStatusIgnoreCaseAndSpecializationIgnoreCaseOrderByNameAsc(
            String availabilityStatus, String specialization);

    Optional<Practitioner> findByAuthUserId(Long authUserId);

    boolean existsByAuthUserId(Long authUserId);

    boolean existsByAuthUserIdAndPractitionerIdNot(Long authUserId, Long practitionerId);
}
