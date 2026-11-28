package com.healthconnect.appointment;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/appointments")
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final AppointmentReferenceValidator referenceValidator;

    public AppointmentController(
            AppointmentService appointmentService,
            AppointmentReferenceValidator referenceValidator) {
        this.appointmentService = appointmentService;
        this.referenceValidator = referenceValidator;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    public ResponseEntity<AppointmentResponse> create(
            @Valid @RequestBody AppointmentRequest request,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        if (hasRole(authentication, "PATIENT")) {
            requirePatientOwner(request.patientId(), authorizationHeader);
        }
        AppointmentResponse created = appointmentService.create(request, authorizationHeader);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{appointmentId}")
                .buildAndExpand(created.appointmentId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT', 'PRACTITIONER')")
    public List<AppointmentResponse> findAll(
            @RequestParam(value = "patientId", required = false) @Positive Long patientId,
            @RequestParam(value = "practitionerId", required = false) @Positive Long practitionerId,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        if (hasRole(authentication, "PATIENT")) {
            Long ownPatientId = referenceValidator.getCurrentPatientId(authorizationHeader);
            if (patientId != null && !patientId.equals(ownPatientId)) {
                throw forbidden("Patients may view only their own appointments");
            }
            return practitionerId == null
                    ? appointmentService.findByPatientId(ownPatientId)
                    : appointmentService.findByPatientAndPractitioner(ownPatientId, practitionerId);
        }
        if (hasRole(authentication, "PRACTITIONER")) {
            Long ownPractitionerId = referenceValidator.getCurrentPractitionerId(authorizationHeader);
            if (practitionerId != null && !practitionerId.equals(ownPractitionerId)) {
                throw forbidden("Practitioners may view only their assigned appointments");
            }
            return patientId == null
                    ? appointmentService.findByPractitionerId(ownPractitionerId)
                    : appointmentService.findByPatientAndPractitioner(patientId, ownPractitionerId);
        }
        if (patientId != null && practitionerId != null) {
            return appointmentService.findByPatientAndPractitioner(patientId, practitionerId);
        }
        if (patientId != null) {
            return appointmentService.findByPatientId(patientId);
        }
        if (practitionerId != null) {
            return appointmentService.findByPractitionerId(practitionerId);
        }
        return appointmentService.findAll();
    }

    @GetMapping("/{appointmentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT', 'PRACTITIONER')")
    public AppointmentResponse findById(
            @PathVariable("appointmentId") Long appointmentId,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        AppointmentResponse appointment = appointmentService.findById(appointmentId);
        requireAppointmentOwner(appointment, authentication, authorizationHeader);
        return appointment;
    }

    @PutMapping("/{appointmentId}")
    @PreAuthorize("hasRole('ADMIN')")
    public AppointmentResponse update(
            @PathVariable("appointmentId") Long appointmentId,
            @Valid @RequestBody AppointmentRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        return appointmentService.update(appointmentId, request, authorizationHeader);
    }

    @PatchMapping("/{appointmentId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT', 'PRACTITIONER')")
    public AppointmentResponse updateStatus(
            @PathVariable("appointmentId") Long appointmentId,
            @Valid @RequestBody AppointmentStatusRequest request,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        AppointmentResponse current = appointmentService.findById(appointmentId);
        requireAppointmentOwner(current, authentication, authorizationHeader);
        if (hasRole(authentication, "PATIENT")
                && request.appointmentStatus() != AppointmentStatus.CANCELLED) {
            throw forbidden("Patients may only cancel their own appointments");
        }
        if (hasRole(authentication, "PRACTITIONER")
                && request.appointmentStatus() != AppointmentStatus.CONFIRMED
                && request.appointmentStatus() != AppointmentStatus.COMPLETED) {
            throw forbidden("Practitioners may only confirm or complete assigned appointments");
        }
        return appointmentService.updateStatus(appointmentId, request);
    }

    @DeleteMapping("/{appointmentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    public ResponseEntity<Void> delete(
            @PathVariable("appointmentId") Long appointmentId,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        AppointmentResponse appointment = appointmentService.findById(appointmentId);
        requireAppointmentOwner(appointment, authentication, authorizationHeader);
        if (hasRole(authentication, "PATIENT")) {
            requirePatientOwner(appointment.patientId(), authorizationHeader);
        }
        appointmentService.delete(appointmentId);
        return ResponseEntity.noContent().build();
    }

    private void requireAppointmentOwner(
            AppointmentResponse appointment, Authentication authentication, String authorizationHeader) {
        if (hasRole(authentication, "ADMIN")) {
            return;
        }
        if (hasRole(authentication, "PATIENT")) {
            requirePatientOwner(appointment.patientId(), authorizationHeader);
            return;
        }
        Long ownPractitionerId = referenceValidator.getCurrentPractitionerId(authorizationHeader);
        if (!appointment.practitionerId().equals(ownPractitionerId)) {
            throw forbidden("Practitioners may access only their assigned appointments");
        }
    }

    private void requirePatientOwner(Long patientId, String authorizationHeader) {
        Long ownPatientId = referenceValidator.getCurrentPatientId(authorizationHeader);
        if (!patientId.equals(ownPatientId)) {
            throw forbidden("Patients may access only their own appointments");
        }
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }

    private ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, message);
    }
}
