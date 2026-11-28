package com.healthconnect.practitioner;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PractitionerService {

    private final PractitionerRepository practitionerRepository;

    public PractitionerService(PractitionerRepository practitionerRepository) {
        this.practitionerRepository = practitionerRepository;
    }

    public PractitionerResponse create(PractitionerRequest request) {
        if (request.authUserId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A Practitioner Auth account must be linked before profile creation");
        }
        if (practitionerRepository.existsByAuthUserId(request.authUserId())) {
            throw new ApiException(HttpStatus.CONFLICT, "That Auth account is already linked to a practitioner profile");
        }
        Practitioner practitioner = new Practitioner();
        apply(practitioner, request);
        return PractitionerResponse.from(practitionerRepository.saveAndFlush(practitioner));
    }

    @Transactional(readOnly = true)
    public List<PractitionerResponse> findAll(boolean availableOnly) {
        List<Practitioner> practitioners = availableOnly
                ? practitionerRepository.findByAvailabilityStatusIgnoreCaseOrderByNameAsc("AVAILABLE")
                : practitionerRepository.findAll();
        return practitioners.stream()
                .map(PractitionerResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PractitionerResponse> findBySpecialization(String specialization, boolean availableOnly) {
        List<Practitioner> practitioners = availableOnly
                ? practitionerRepository
                        .findByAvailabilityStatusIgnoreCaseAndSpecializationIgnoreCaseOrderByNameAsc(
                                "AVAILABLE", specialization.trim())
                : practitionerRepository.findBySpecializationIgnoreCaseOrderByNameAsc(specialization.trim());
        return practitioners.stream()
                .map(PractitionerResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PractitionerResponse findById(Long practitionerId) {
        return practitionerRepository.findById(practitionerId)
                .map(PractitionerResponse::from)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Practitioner not found: " + practitionerId));
    }

    @Transactional(readOnly = true)
    public PractitionerResponse findAvailableById(Long practitionerId) {
        Practitioner practitioner = getPractitioner(practitionerId);
        if (!"AVAILABLE".equalsIgnoreCase(practitioner.getAvailabilityStatus())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Practitioner not found: " + practitionerId);
        }
        return PractitionerResponse.from(practitioner);
    }

    @Transactional(readOnly = true)
    public PractitionerResponse findByAuthUserId(Long authUserId) {
        return practitionerRepository.findByAuthUserId(authUserId)
                .map(PractitionerResponse::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Practitioner profile not found"));
    }

    @Transactional(readOnly = true)
    public PractitionerResponse findOwnedById(Long practitionerId, Long authUserId) {
        Practitioner practitioner = getPractitioner(practitionerId);
        requireOwner(practitioner, authUserId);
        return PractitionerResponse.from(practitioner);
    }

    public PractitionerResponse update(Long practitionerId, PractitionerRequest request) {
        Practitioner practitioner = getPractitioner(practitionerId);
        if (request.authUserId() != null
                && practitionerRepository.existsByAuthUserIdAndPractitionerIdNot(
                        request.authUserId(), practitionerId)) {
            throw new ApiException(HttpStatus.CONFLICT, "That Auth account is already linked to another practitioner");
        }
        apply(practitioner, request);
        return PractitionerResponse.from(practitionerRepository.saveAndFlush(practitioner));
    }

    public PractitionerResponse updateOwnProfile(Long authUserId, PractitionerRequest request) {
        Practitioner practitioner = findPractitionerByAuthUserId(authUserId);
        applyProfile(practitioner, request);
        return PractitionerResponse.from(practitionerRepository.saveAndFlush(practitioner));
    }

    public PractitionerResponse updateAvailability(
            Long practitionerId, PractitionerAvailabilityRequest request) {
        Practitioner practitioner = getPractitioner(practitionerId);
        practitioner.setAvailabilityStatus(request.availabilityStatus());
        return PractitionerResponse.from(practitionerRepository.saveAndFlush(practitioner));
    }

    public PractitionerResponse updateOwnAvailability(
            Long authUserId, PractitionerAvailabilityRequest request) {
        Practitioner practitioner = findPractitionerByAuthUserId(authUserId);
        practitioner.setAvailabilityStatus(request.availabilityStatus());
        return PractitionerResponse.from(practitionerRepository.saveAndFlush(practitioner));
    }

    public void delete(Long practitionerId) {
        Practitioner practitioner = getPractitioner(practitionerId);
        practitionerRepository.delete(practitioner);
    }

    private Practitioner getPractitioner(Long practitionerId) {
        return practitionerRepository.findById(practitionerId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Practitioner not found: " + practitionerId));
    }

    private void apply(Practitioner practitioner, PractitionerRequest request) {
        if (request.authUserId() != null) {
            practitioner.setAuthUserId(request.authUserId());
        }
        applyProfile(practitioner, request);
    }

    private void applyProfile(Practitioner practitioner, PractitionerRequest request) {
        practitioner.setName(request.name().trim());
        practitioner.setSpecialization(request.specialization().trim());
        practitioner.setConsultationFee(request.consultationFee());
        practitioner.setAvailabilityStatus(request.availabilityStatus());
    }

    private Practitioner findPractitionerByAuthUserId(Long authUserId) {
        return practitionerRepository.findByAuthUserId(authUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Practitioner profile not found"));
    }

    private void requireOwner(Practitioner practitioner, Long authUserId) {
        if (practitioner.getAuthUserId() == null || !practitioner.getAuthUserId().equals(authUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Practitioners may access only their own profile");
        }
    }
}
