package com.healthconnect.practitioner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PractitionerServiceTest {

    @Mock
    private PractitionerRepository practitionerRepository;

    @InjectMocks
    private PractitionerService practitionerService;

    @Test
    void searchUsesCaseInsensitiveSpecializationRepositoryQuery() {
        Practitioner practitioner = new Practitioner();
        practitioner.setPractitionerId(7L);
        practitioner.setName("Dr. Demo");
        practitioner.setSpecialization("Cardiology");
        practitioner.setConsultationFee(new BigDecimal("125.00"));
        practitioner.setAvailabilityStatus("AVAILABLE");
        when(practitionerRepository.findBySpecializationIgnoreCaseOrderByNameAsc("Cardiology"))
                .thenReturn(List.of(practitioner));

        List<PractitionerResponse> results = practitionerService.findBySpecialization(" Cardiology ", false);

        assertEquals(1, results.size());
        assertEquals(7L, results.get(0).practitionerId());
        verify(practitionerRepository).findBySpecializationIgnoreCaseOrderByNameAsc("Cardiology");
    }

    @Test
    void createMapsValidatedRequestToEntity() {
        when(practitionerRepository.saveAndFlush(any(Practitioner.class))).thenAnswer(invocation -> {
            Practitioner practitioner = invocation.getArgument(0);
            practitioner.setPractitionerId(9L);
            return practitioner;
        });

        PractitionerResponse response = practitionerService.create(new PractitionerRequest(
                "  Dr. Demo  ", "  Cardiology ", new BigDecimal("125.00"), "AVAILABLE", 7001L));

        assertEquals(9L, response.practitionerId());
        assertEquals("Dr. Demo", response.name());
        assertEquals("Cardiology", response.specialization());
    }
}
