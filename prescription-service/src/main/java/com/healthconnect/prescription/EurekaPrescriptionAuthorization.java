package com.healthconnect.prescription;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class EurekaPrescriptionAuthorization implements PrescriptionAuthorization {

    private final RestClient serviceRestClient;

    public EurekaPrescriptionAuthorization(RestClient serviceRestClient) {
        this.serviceRestClient = serviceRestClient;
    }

    @Override
    public void requireAuthenticated(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")
                || authorizationHeader.substring(7).isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "A valid Bearer token is required");
        }

        try {
            serviceRestClient.get()
                    .uri("http://auth-service/auth/verify")
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Unauthorized exception) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "The Bearer token is invalid or expired");
        } catch (HttpClientErrorException.Forbidden exception) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The authenticated user is not authorized");
        } catch (RestClientException | IllegalStateException exception) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to verify authorization with auth-service; ensure it is registered and healthy");
        }
    }
}
