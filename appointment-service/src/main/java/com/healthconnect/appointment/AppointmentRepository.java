package com.healthconnect.appointment;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByPatientIdOrderByAppointmentTimeAsc(Long patientId);

    List<Appointment> findByPractitionerIdOrderByAppointmentTimeAsc(Long practitionerId);

    List<Appointment> findByPatientIdAndPractitionerIdOrderByAppointmentTimeAsc(
            Long patientId, Long practitionerId);

    boolean existsByPractitionerIdAndAppointmentTimeAndAppointmentStatusIn(
            Long practitionerId, LocalDateTime appointmentTime, Collection<AppointmentStatus> statuses);

    boolean existsByPractitionerIdAndAppointmentTimeAndAppointmentStatusInAndAppointmentIdNot(
            Long practitionerId, LocalDateTime appointmentTime, Collection<AppointmentStatus> statuses,
            Long appointmentId);
}
