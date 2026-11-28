package com.healthconnect.prescription;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/prescriptions")
@Validated
@SecurityRequirement(name = "bearerAuth")
public class PrescriptionController {

    private final PrescriptionService prescriptionService;

    public PrescriptionController(PrescriptionService prescriptionService) {
        this.prescriptionService = prescriptionService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PRACTITIONER')")
    public ResponseEntity<PrescriptionResponse> create(
            @Valid @RequestBody PrescriptionRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        PrescriptionResponse created = prescriptionService.create(request, authorizationHeader);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{prescriptionId}")
                .buildAndExpand(created.prescriptionId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT', 'PRACTITIONER')")
    public List<PrescriptionResponse> findAll(
            @RequestParam(value = "appointmentId", required = false) @Positive Long appointmentId,
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        if (appointmentId == null) {
            if (!hasRole(authentication, "ADMIN")) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Only administrators may list all prescriptions");
            }
            return prescriptionService.findAll();
        }
        return prescriptionService.findByAppointmentId(appointmentId, authorizationHeader);
    }

    @GetMapping("/{prescriptionId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT', 'PRACTITIONER')")
    public PrescriptionResponse findById(
            @PathVariable("prescriptionId") Long prescriptionId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        return prescriptionService.findById(prescriptionId, authorizationHeader);
    }

    @PutMapping("/{prescriptionId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PRACTITIONER')")
    public PrescriptionResponse update(
            @PathVariable("prescriptionId") Long prescriptionId,
            @Valid @RequestBody PrescriptionRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        return prescriptionService.update(prescriptionId, request, authorizationHeader);
    }

    @DeleteMapping("/{prescriptionId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PRACTITIONER')")
    public ResponseEntity<Void> delete(
            @PathVariable("prescriptionId") Long prescriptionId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        prescriptionService.delete(prescriptionId, authorizationHeader);
        return ResponseEntity.noContent().build();
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }
}
