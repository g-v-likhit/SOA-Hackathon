package com.healthconnect.prescription;

import java.util.List;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PrescriptionService {

    private final PrescriptionRepository prescriptionRepository;
    private final AppointmentConsultationValidator appointmentValidator;

    public PrescriptionService(
            PrescriptionRepository prescriptionRepository,
            AppointmentConsultationValidator appointmentValidator) {
        this.prescriptionRepository = prescriptionRepository;
        this.appointmentValidator = appointmentValidator;
    }

    public PrescriptionResponse create(PrescriptionRequest request, String authorizationHeader) {
        appointmentValidator.requireCompletedAppointment(request.appointmentId(), authorizationHeader);
        Prescription prescription = new Prescription();
        apply(prescription, request);
        return PrescriptionResponse.from(prescriptionRepository.saveAndFlush(prescription));
    }

    @Transactional(readOnly = true)
    public List<PrescriptionResponse> findAll() {
        return prescriptionRepository.findAll().stream()
                .map(PrescriptionResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PrescriptionResponse findById(Long prescriptionId, String authorizationHeader) {
        Prescription prescription = getPrescription(prescriptionId);
        appointmentValidator.requireAccessibleAppointment(prescription.getAppointmentId(), authorizationHeader);
        return PrescriptionResponse.from(prescription);
    }

    @Transactional(readOnly = true)
    public List<PrescriptionResponse> findByAppointmentId(Long appointmentId, String authorizationHeader) {
        appointmentValidator.requireAccessibleAppointment(appointmentId, authorizationHeader);
        return prescriptionRepository.findByAppointmentIdOrderByIssuedDateDesc(appointmentId).stream()
                .map(PrescriptionResponse::from)
                .toList();
    }

    public PrescriptionResponse update(
            Long prescriptionId, PrescriptionRequest request, String authorizationHeader) {
        Prescription prescription = getPrescription(prescriptionId);
        appointmentValidator.requireAccessibleAppointment(prescription.getAppointmentId(), authorizationHeader);
        appointmentValidator.requireCompletedAppointment(request.appointmentId(), authorizationHeader);
        ensureActive(prescription);
        apply(prescription, request);
        return PrescriptionResponse.from(prescriptionRepository.saveAndFlush(prescription));
    }

    public void delete(Long prescriptionId, String authorizationHeader) {
        Prescription prescription = getPrescription(prescriptionId);
        appointmentValidator.requireAccessibleAppointment(prescription.getAppointmentId(), authorizationHeader);
        if (prescription.getVoidedAt() == null) {
            prescription.setVoidedAt(Instant.now());
            prescriptionRepository.saveAndFlush(prescription);
        }
    }

    private void apply(Prescription prescription, PrescriptionRequest request) {
        prescription.setAppointmentId(request.appointmentId());
        prescription.setMedicationDetails(request.medicationDetails().trim());
        prescription.setInstructions(request.instructions().trim());
    }

    private Prescription getPrescription(Long prescriptionId) {
        return prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Prescription not found: " + prescriptionId));
    }

    private void ensureActive(Prescription prescription) {
        if (prescription.getVoidedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Voided prescriptions cannot be updated");
        }
    }
}
