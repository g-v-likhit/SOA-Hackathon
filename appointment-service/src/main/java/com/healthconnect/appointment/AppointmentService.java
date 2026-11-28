package com.healthconnect.appointment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AppointmentService {

    private static final Set<AppointmentStatus> ACTIVE_STATUSES =
            Set.of(AppointmentStatus.SCHEDULED, AppointmentStatus.CONFIRMED);

    private final AppointmentRepository appointmentRepository;
    private final AppointmentReferenceValidator referenceValidator;

    public AppointmentService(
            AppointmentRepository appointmentRepository, AppointmentReferenceValidator referenceValidator) {
        this.appointmentRepository = appointmentRepository;
        this.referenceValidator = referenceValidator;
    }

    public AppointmentResponse create(AppointmentRequest request) {
        return create(request, null);
    }

    public AppointmentResponse create(AppointmentRequest request, String authorizationHeader) {
        if (request.appointmentStatus() != null
                && request.appointmentStatus() != AppointmentStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New appointments must start as SCHEDULED");
        }
        referenceValidator.requirePatient(request.patientId(), authorizationHeader);
        referenceValidator.requirePractitioner(request.practitionerId(), authorizationHeader);
        ensureNoConflict(request.practitionerId(), request.appointmentTime(), null);

        Appointment appointment = new Appointment();
        apply(appointment, request);
        return AppointmentResponse.from(appointmentRepository.saveAndFlush(appointment));
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> findAll() {
        return responses(appointmentRepository.findAll());
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> findByPatientId(Long patientId) {
        return responses(appointmentRepository.findByPatientIdOrderByAppointmentTimeAsc(patientId));
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> findByPractitionerId(Long practitionerId) {
        return responses(appointmentRepository.findByPractitionerIdOrderByAppointmentTimeAsc(practitionerId));
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> findByPatientAndPractitioner(Long patientId, Long practitionerId) {
        return responses(appointmentRepository
                .findByPatientIdAndPractitionerIdOrderByAppointmentTimeAsc(patientId, practitionerId));
    }

    private List<AppointmentResponse> responses(List<Appointment> appointments) {
        return appointments.stream()
                .map(AppointmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AppointmentResponse findById(Long appointmentId) {
        return AppointmentResponse.from(getAppointment(appointmentId));
    }

    public AppointmentResponse update(Long appointmentId, AppointmentRequest request) {
        return update(appointmentId, request, null);
    }

    public AppointmentResponse update(
            Long appointmentId, AppointmentRequest request, String authorizationHeader) {
        Appointment appointment = getAppointment(appointmentId);
        if (!ACTIVE_STATUSES.contains(appointment.getAppointmentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cancelled or completed appointments cannot be edited");
        }
        referenceValidator.requirePatient(request.patientId(), authorizationHeader);
        referenceValidator.requirePractitioner(request.practitionerId(), authorizationHeader);
        if (request.appointmentStatus() != null) {
            transitionTo(appointment, request.appointmentStatus());
        }
        if (ACTIVE_STATUSES.contains(appointment.getAppointmentStatus())) {
            ensureNoConflict(request.practitionerId(), request.appointmentTime(), appointmentId);
        }
        apply(appointment, request);
        return AppointmentResponse.from(appointmentRepository.saveAndFlush(appointment));
    }

    public void delete(Long appointmentId) {
        Appointment appointment = getAppointment(appointmentId);
        if (appointment.getAppointmentStatus() == AppointmentStatus.CANCELLED) {
            return;
        }
        transitionTo(appointment, AppointmentStatus.CANCELLED);
        appointmentRepository.saveAndFlush(appointment);
    }

    public AppointmentResponse updateStatus(Long appointmentId, AppointmentStatusRequest request) {
        Appointment appointment = getAppointment(appointmentId);
        transitionTo(appointment, request.appointmentStatus());
        return AppointmentResponse.from(appointmentRepository.saveAndFlush(appointment));
    }

    private void apply(Appointment appointment, AppointmentRequest request) {
        appointment.setPatientId(request.patientId());
        appointment.setPractitionerId(request.practitionerId());
        appointment.setAppointmentTime(request.appointmentTime());
        if (appointment.getAppointmentStatus() == null) {
            appointment.setAppointmentStatus(AppointmentStatus.SCHEDULED);
        }
    }

    private void ensureNoConflict(Long practitionerId, LocalDateTime appointmentTime, Long appointmentId) {
        boolean conflict = appointmentId == null
                ? appointmentRepository.existsByPractitionerIdAndAppointmentTimeAndAppointmentStatusIn(
                        practitionerId, appointmentTime, ACTIVE_STATUSES)
                : appointmentRepository.existsByPractitionerIdAndAppointmentTimeAndAppointmentStatusInAndAppointmentIdNot(
                        practitionerId, appointmentTime, ACTIVE_STATUSES, appointmentId);
        if (conflict) {
            throw new ApiException(HttpStatus.CONFLICT, "The practitioner already has an appointment at that time");
        }
    }

    private void transitionTo(Appointment appointment, AppointmentStatus nextStatus) {
        AppointmentStatus currentStatus = appointment.getAppointmentStatus();
        boolean allowed = currentStatus == nextStatus
                || (currentStatus == AppointmentStatus.SCHEDULED
                        && Set.of(AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED).contains(nextStatus))
                || (currentStatus == AppointmentStatus.CONFIRMED
                        && Set.of(AppointmentStatus.COMPLETED, AppointmentStatus.CANCELLED).contains(nextStatus));
        if (!allowed) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Appointment status cannot transition from " + currentStatus + " to " + nextStatus);
        }
        appointment.setAppointmentStatus(nextStatus);
    }

    private Appointment getAppointment(Long appointmentId) {
        return appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Appointment not found: " + appointmentId));
    }
}
