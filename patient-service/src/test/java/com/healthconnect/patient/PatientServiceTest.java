package com.healthconnect.patient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PatientServiceTest {

    @Mock
    private PatientRepository patientRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private PatientService patientService;

    @Test
    void createNormalizesEmailAndStoresOnlyEncodedPassword() {
        when(patientRepository.existsByEmailIgnoreCase("alex@example.test")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass-2026!")).thenReturn("bcrypt-hash");
        when(patientRepository.saveAndFlush(any(Patient.class))).thenAnswer(invocation -> {
            Patient patient = invocation.getArgument(0);
            patient.setPatientId(10L);
            return patient;
        });

        PatientResponse response = patientService.create(new PatientRequest(
                "Alex Demo", " Alex@Example.Test ", "StrongPass-2026!", "Synthetic history"));

        assertEquals(10L, response.patientId());
        assertEquals("alex@example.test", response.email());
        ArgumentCaptor<Patient> patientCaptor = ArgumentCaptor.forClass(Patient.class);
        verify(patientRepository).saveAndFlush(patientCaptor.capture());
        assertEquals("bcrypt-hash", patientCaptor.getValue().getPassword());
    }

    @Test
    void duplicateEmailReturnsConflictWithoutSaving() {
        when(patientRepository.existsByEmailIgnoreCase("alex@example.test")).thenReturn(true);

        ApiException exception = assertThrows(ApiException.class, () -> patientService.create(
                new PatientRequest("Alex Demo", "alex@example.test", "StrongPass-2026!", null)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(patientRepository, never()).saveAndFlush(any(Patient.class));
    }
}
