package com.healthconnect.appointment;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class EurekaAppointmentReferenceValidator implements AppointmentReferenceValidator {

    private final RestClient serviceRestClient;

    public EurekaAppointmentReferenceValidator(RestClient serviceRestClient) {
        this.serviceRestClient = serviceRestClient;
    }

    @Override
    public void requirePatient(Long patientId, String authorizationHeader) {
        verifyReference("patient-service", "/api/patients/{id}", patientId, "Patient", authorizationHeader);
    }

    @Override
    public void requirePractitioner(Long practitionerId, String authorizationHeader) {
        verifyReference(
                "practitioner-service", "/api/practitioners/{id}", practitionerId, "Practitioner", authorizationHeader);
    }

    @Override
    public Long getCurrentPatientId(String authorizationHeader) {
        PatientIdentity identity =
                getIdentityId("patient-service", "/api/patients/me", authorizationHeader, PatientIdentity.class);
        if (identity == null || identity.patientId() == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Patient Service returned an invalid identity response");
        }
        return identity.patientId();
    }

    @Override
    public Long getCurrentPractitionerId(String authorizationHeader) {
        PractitionerIdentity identity = getIdentityId(
                "practitioner-service", "/api/practitioners/me", authorizationHeader, PractitionerIdentity.class);
        if (identity == null || identity.practitionerId() == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Practitioner Service returned an invalid identity response");
        }
        return identity.practitionerId();
    }

    private void verifyReference(
            String service, String path, Long id, String resourceName, String authorizationHeader) {
        requireBearerToken(authorizationHeader);
        try {
            serviceRestClient.get()
                    .uri("http://" + service + path, id)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound exception) {
            throw new ApiException(HttpStatus.NOT_FOUND, resourceName + " not found: " + id);
        } catch (HttpClientErrorException.Unauthorized exception) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "The caller's bearer token was rejected by " + service);
        } catch (HttpClientErrorException.Forbidden exception) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The caller cannot access the referenced " + resourceName.toLowerCase());
        } catch (RestClientException | IllegalStateException exception) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to verify " + resourceName.toLowerCase() + " with "
                            + service + "; ensure it is registered and healthy");
        }
    }

    private <T> T getIdentityId(String service, String path, String authorizationHeader, Class<T> responseType) {
        requireBearerToken(authorizationHeader);
        try {
            return serviceRestClient.get()
                    .uri("http://" + service + path)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .body(responseType);
        } catch (HttpClientErrorException.NotFound exception) {
            throw new ApiException(HttpStatus.NOT_FOUND, "The authenticated user has no linked profile");
        } catch (HttpClientErrorException.Unauthorized exception) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "The caller's bearer token was rejected by " + service);
        } catch (HttpClientErrorException.Forbidden exception) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The authenticated user cannot access that profile");
        } catch (RestClientException | IllegalStateException exception) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to resolve the authenticated user through " + service);
        }
    }

    private void requireBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")
                || authorizationHeader.substring(7).isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "A valid Bearer token is required");
        }
    }

    private record PatientIdentity(Long patientId) {
    }

    private record PractitionerIdentity(Long practitionerId) {
    }
}
