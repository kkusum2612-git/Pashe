package com.pashe.app.blood.donor;

import com.pashe.app.healthpassport.HealthPassportRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DonorProfileUnifiedTest {
    private final DonorProfileRepository donors = mock(DonorProfileRepository.class);
    private final HealthPassportRepository medical = mock(HealthPassportRepository.class);
    private final DonorProfileService service = new DonorProfileService(donors, medical);
    private final UUID owner = UUID.randomUUID();
    private final DonorProfileRequest input = new DonorProfileRequest("O+", "Dhaka", null, false);

    @Test void legacyPutKeepsMedicalGroupInSync() {
        service.saveProfile(owner, input);
        var order = inOrder(medical, donors);
        order.verify(medical).lockUser(owner);
        order.verify(medical).saveBloodGroup(owner, "O+");
        order.verify(donors).save(owner, input);
    }

    @Test void preferencesSaveDoesNotChangeMedicalGroup() {
        when(medical.findBloodGroup(owner)).thenReturn(Optional.of("O+"));
        service.savePreferences(owner, input);
        verify(medical).lockUser(owner);
        verify(donors).save(owner, input);
        verify(medical, never()).saveBloodGroup(any(), any());
    }

    @Test void staleOrUnknownGroupCannotEnrollOrOverwriteMedicalInformation() {
        when(medical.findBloodGroup(owner)).thenReturn(Optional.of("B+"), Optional.of("UNKNOWN"), Optional.empty());
        for (int i = 0; i < 3; i++) {
            assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                    () -> service.savePreferences(owner, input)).getStatusCode());
        }
        verifyNoInteractions(donors);
        verify(medical, never()).saveBloodGroup(any(), any());
    }
}
