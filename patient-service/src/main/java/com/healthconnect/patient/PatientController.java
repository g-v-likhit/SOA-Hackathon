package com.healthconnect.patient;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/patients")
@SecurityRequirement(name = "bearerAuth")
public class PatientController {

    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    public ResponseEntity<PatientResponse> create(
            @Valid @RequestBody PatientRequest request,
            Authentication authentication) {
        if (!isAdmin(authentication) && !request.email().equalsIgnoreCase(authentication.getName())) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "Patients may create only their own profile");
        }
        PatientResponse createdPatient = patientService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{patientId}")
                .buildAndExpand(createdPatient.patientId())
                .toUri();
        return ResponseEntity.created(location).body(createdPatient);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<PatientResponse> findAll() {
        return patientService.findAll();
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public PatientResponse findOwnProfile(Authentication authentication) {
        return patientService.findByEmail(authentication.getName());
    }

    @GetMapping("/{patientId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    public PatientResponse findById(@PathVariable("patientId") Long patientId, Authentication authentication) {
        return isAdmin(authentication)
                ? patientService.findById(patientId)
                : patientService.findOwnedById(patientId, authentication.getName());
    }

    @PutMapping("/{patientId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    public PatientResponse update(
            @PathVariable("patientId") Long patientId,
            @Valid @RequestBody PatientRequest request,
            Authentication authentication) {
        if (isAdmin(authentication)) {
            return patientService.update(patientId, request);
        }
        return patientService.updateOwnProfile(patientId, authentication.getName(), request);
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public PatientResponse updateOwnProfile(
            @Valid @RequestBody PatientRequest request,
            Authentication authentication) {
        return patientService.updateOwnProfile(authentication.getName(), request);
    }

    @DeleteMapping("/{patientId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable("patientId") Long patientId) {
        patientService.delete(patientId);
        return ResponseEntity.noContent().build();
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }
}
