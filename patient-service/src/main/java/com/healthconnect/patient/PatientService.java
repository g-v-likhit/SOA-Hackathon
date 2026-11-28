package com.healthconnect.patient;

import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PatientService {

    private final PatientRepository patientRepository;
    private final PasswordEncoder passwordEncoder;

    public PatientService(PatientRepository patientRepository, PasswordEncoder passwordEncoder) {
        this.patientRepository = patientRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public PatientResponse create(PatientRequest request) {
        String email = normalizeEmail(request.email());
        if (patientRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "A patient with this email already exists");
        }

        Patient patient = new Patient();
        patient.setName(request.name());
        patient.setEmail(email);
        patient.setPassword(passwordEncoder.encode(request.password()));
        patient.setMedicalHistorySummary(request.medicalHistorySummary());
        return PatientResponse.from(patientRepository.saveAndFlush(patient));
    }

    @Transactional(readOnly = true)
    public List<PatientResponse> findAll() {
        return patientRepository.findAll().stream()
                .map(PatientResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PatientResponse findById(Long patientId) {
        return PatientResponse.from(getPatient(patientId));
    }

    @Transactional(readOnly = true)
    public PatientResponse findByEmail(String email) {
        return PatientResponse.from(patientRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Patient profile not found")));
    }

    @Transactional(readOnly = true)
    public PatientResponse findOwnedById(Long patientId, String email) {
        Patient patient = getPatient(patientId);
        requireOwner(patient, email);
        return PatientResponse.from(patient);
    }

    public PatientResponse update(Long patientId, PatientRequest request) {
        Patient patient = getPatient(patientId);
        String email = normalizeEmail(request.email());
        if (!patient.getEmail().equalsIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Changing the login email requires an Auth account update workflow");
        }
        if (patientRepository.existsByEmailIgnoreCaseAndPatientIdNot(email, patientId)) {
            throw new ApiException(HttpStatus.CONFLICT, "A patient with this email already exists");
        }

        patient.setName(request.name());
        patient.setEmail(email);
        patient.setPassword(passwordEncoder.encode(request.password()));
        patient.setMedicalHistorySummary(request.medicalHistorySummary());
        return PatientResponse.from(patientRepository.saveAndFlush(patient));
    }

    public PatientResponse updateOwnProfile(Long patientId, String email, PatientRequest request) {
        Patient patient = getPatient(patientId);
        requireOwner(patient, email);
        if (!patient.getEmail().equalsIgnoreCase(normalizeEmail(request.email()))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Patients cannot change the identity email on their profile");
        }
        patient.setName(request.name().trim());
        patient.setMedicalHistorySummary(request.medicalHistorySummary());
        return PatientResponse.from(patientRepository.saveAndFlush(patient));
    }

    public PatientResponse updateOwnProfile(String email, PatientRequest request) {
        Patient patient = patientRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Patient profile not found"));
        return updateOwnProfile(patient.getPatientId(), email, request);
    }

    public void delete(Long patientId) {
        Patient patient = getPatient(patientId);
        patientRepository.delete(patient);
    }

    private Patient getPatient(Long patientId) {
        return patientRepository.findById(patientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Patient not found: " + patientId));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void requireOwner(Patient patient, String email) {
        if (!patient.getEmail().equalsIgnoreCase(normalizeEmail(email))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Patients may access only their own profile");
        }
    }
}
