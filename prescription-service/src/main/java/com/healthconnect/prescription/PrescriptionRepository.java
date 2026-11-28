package com.healthconnect.prescription;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {

    List<Prescription> findByAppointmentIdOrderByIssuedDateDesc(Long appointmentId);
}
