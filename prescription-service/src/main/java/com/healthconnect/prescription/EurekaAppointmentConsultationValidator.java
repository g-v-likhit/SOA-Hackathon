package com.healthconnect.prescription;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class EurekaAppointmentConsultationValidator implements AppointmentConsultationValidator {

    private final RestClient serviceRestClient;

    public EurekaAppointmentConsultationValidator(RestClient serviceRestClient) {
        this.serviceRestClient = serviceRestClient;
    }

    @Override
    public void requireCompletedAppointment(Long appointmentId, String authorizationHeader) {
        AppointmentStatusResponse appointment = getAppointment(appointmentId, authorizationHeader);
        if (!"COMPLETED".equals(appointment.appointmentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Prescriptions can only be issued for completed consultations");
        }
    }

    @Override
    public void requireAccessibleAppointment(Long appointmentId, String authorizationHeader) {
        getAppointment(appointmentId, authorizationHeader);
    }

    private AppointmentStatusResponse getAppointment(Long appointmentId, String authorizationHeader) {
        try {
            AppointmentStatusResponse appointment = serviceRestClient.get()
                    .uri("http://appointment-service/api/appointments/{id}", appointmentId)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .body(AppointmentStatusResponse.class);
            if (appointment == null || appointment.appointmentStatus() == null) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Appointment service returned an invalid response");
            }
            return appointment;
        } catch (HttpClientErrorException.NotFound exception) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Appointment not found: " + appointmentId);
        } catch (HttpClientErrorException.Unauthorized exception) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "The caller's bearer token was rejected by appointment-service");
        } catch (HttpClientErrorException.Forbidden exception) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The caller cannot access that appointment");
        } catch (RestClientException | IllegalStateException exception) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to verify appointment with appointment-service; ensure it is registered and healthy");
        }
    }

    private record AppointmentStatusResponse(String appointmentStatus) {
    }
}
