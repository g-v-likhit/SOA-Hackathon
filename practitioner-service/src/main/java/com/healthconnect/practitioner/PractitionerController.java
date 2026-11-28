package com.healthconnect.practitioner;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/practitioners")
@Validated
@SecurityRequirement(name = "bearerAuth")
public class PractitionerController {

    private final PractitionerService practitionerService;

    public PractitionerController(PractitionerService practitionerService) {
        this.practitionerService = practitionerService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PractitionerResponse> create(@Valid @RequestBody PractitionerRequest request) {
        PractitionerResponse createdPractitioner = practitionerService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{practitionerId}")
                .buildAndExpand(createdPractitioner.practitionerId())
                .toUri();
        return ResponseEntity.created(location).body(createdPractitioner);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    public List<PractitionerResponse> findAll(
            @RequestParam(value = "specialization", required = false) String specialization,
            Authentication authentication) {
        boolean availableOnly = !isAdmin(authentication);
        if (specialization == null || specialization.isBlank()) {
            return practitionerService.findAll(availableOnly);
        }
        return practitionerService.findBySpecialization(specialization, availableOnly);
    }

    @PostMapping("/recommend")
    @PreAuthorize("hasRole('PATIENT')")
    public java.util.Map<String, Object> recommend(
            @RequestBody java.util.Map<String, String> request) {

        String symptoms = request.get("symptoms");

        if (symptoms == null || symptoms.isBlank() || symptoms.length() > 500) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Enter symptoms between 1 and 500 characters");
        }

        String specialization = DoctorRecommendation.recommend(symptoms);

        return java.util.Map.of(
                "specialization", specialization,
                "doctors", practitionerService.findBySpecialization(specialization, true),
                "disclaimer", "Not a medical diagnosis. For emergencies, seek immediate medical care."
        );
    }

    @GetMapping("/{practitionerId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT', 'PRACTITIONER')")
    public PractitionerResponse findById(
            @PathVariable("practitionerId") Long practitionerId,
            Authentication authentication) {
        if (isAdmin(authentication)) {
            return practitionerService.findById(practitionerId);
        }
        if (hasRole(authentication, "PATIENT")) {
            return practitionerService.findAvailableById(practitionerId);
        }
        return practitionerService.findOwnedById(practitionerId, currentUserId(authentication));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('PRACTITIONER')")
    public PractitionerResponse findOwnProfile(Authentication authentication) {
        return practitionerService.findByAuthUserId(currentUserId(authentication));
    }

    @PutMapping("/{practitionerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public PractitionerResponse update(
            @PathVariable("practitionerId") Long practitionerId,
            @Valid @RequestBody PractitionerRequest request) {
        return practitionerService.update(practitionerId, request);
    }

    @PatchMapping("/{practitionerId}/availability")
    @PreAuthorize("hasRole('ADMIN')")
    public PractitionerResponse updateAvailability(
            @PathVariable("practitionerId") Long practitionerId,
            @Valid @RequestBody PractitionerAvailabilityRequest request) {
        return practitionerService.updateAvailability(practitionerId, request);
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('PRACTITIONER')")
    public PractitionerResponse updateOwnProfile(
            @Valid @RequestBody PractitionerRequest request,
            Authentication authentication) {
        return practitionerService.updateOwnProfile(currentUserId(authentication), request);
    }

    @PatchMapping("/me/availability")
    @PreAuthorize("hasRole('PRACTITIONER')")
    public PractitionerResponse updateOwnAvailability(
            @Valid @RequestBody PractitionerAvailabilityRequest request,
            Authentication authentication) {
        return practitionerService.updateOwnAvailability(currentUserId(authentication), request);
    }

    @DeleteMapping("/{practitionerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable("practitionerId") Long practitionerId) {
        practitionerService.delete(practitionerId);
        return ResponseEntity.noContent().build();
    }

    private boolean isAdmin(Authentication authentication) {
        return hasRole(authentication, "ADMIN");
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }

    private Long currentUserId(Authentication authentication) {
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            Object userId = jwt.getClaims().get("userId");
            if (userId instanceof Number number) {
                return number.longValue();
            }
        }
        throw new com.healthconnect.practitioner.ApiException(
                HttpStatus.FORBIDDEN, "The access token is missing its user identity");
    }
}

