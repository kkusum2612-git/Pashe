package com.pashe.app.healthpassport;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.Base64;
import com.pashe.app.blood.donor.DonorProfileRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HealthPassportServiceTest {
    private final HealthPassportRepository repository = mock(HealthPassportRepository.class);
    private final String key = Base64.getEncoder().encodeToString(new byte[32]);
    private final DonorProfileRepository donors = mock(DonorProfileRepository.class);
    private final HealthPassportTokenService tokens = new HealthPassportTokenService(key);
    private final HealthPassportService service = new HealthPassportService(repository, tokens, donors);
    private final UUID userId = UUID.randomUUID();

    @Test void issuesDifferentTokensAndStoresHashesAndEncryptedRecoveryCopies() {
        when(repository.lockPassport(userId)).thenReturn(true);
        String first = service.issue(userId).token();
        String second = service.issue(userId).token();
        assertTrue(tokens.isValidFormat(first));
        assertNotEquals(first, second);
        var hashes = ArgumentCaptor.forClass(String.class);
        var ciphertext = ArgumentCaptor.forClass(String.class);
        verify(repository, times(2)).replaceToken(eq(userId), hashes.capture(), ciphertext.capture());
        assertEquals(tokens.hash(first), hashes.getAllValues().get(0));
        assertEquals(tokens.hash(second), hashes.getAllValues().get(1));
        assertEquals(64, hashes.getValue().length());
        assertNotEquals(second, hashes.getValue());
        assertNotEquals(second, ciphertext.getValue());
        assertEquals(first, tokens.recover(userId, ciphertext.getAllValues().get(0)));
        assertEquals(second, new HealthPassportTokenService(key).recover(userId, ciphertext.getValue()));
        assertNull(tokens.recover(UUID.randomUUID(), ciphertext.getValue()));
        assertNull(tokens.recover(userId, "invalid"));
        assertNotEquals(tokens.encrypt(userId, second), ciphertext.getValue());
    }

    @Test void ownerRecoversTokenButLegacyAndMismatchedHashesDoNotExposeOne() {
        String token = tokens.generate();
        var summary = new HealthPassport("B+", "", "", "", "", OffsetDateTime.now());
        when(repository.findOwner(userId)).thenReturn(
                Optional.of(new HealthPassportRepository.StoredOwner(summary, tokens.hash(token), tokens.encrypt(userId, token))),
                Optional.of(new HealthPassportRepository.StoredOwner(summary, tokens.hash(token), null)),
                Optional.of(new HealthPassportRepository.StoredOwner(summary, tokens.hash(tokens.generate()), tokens.encrypt(userId, token))),
                Optional.of(new HealthPassportRepository.StoredOwner(summary, null, null)));
        assertEquals(token, service.get(userId).token());
        var legacy = service.get(userId);
        assertTrue(legacy.tokenActive());
        assertNull(legacy.token());
        assertNull(service.get(userId).token());
        assertFalse(service.get(userId).tokenActive());
    }

    @Test void medicalSaveSynchronizesExistingDonorGroupAfterLockingOwner() {
        var input = new HealthPassportRequest("O-", "", "", "", "");
        var summary = new HealthPassport("O-", "", "", "", "", OffsetDateTime.now());
        when(repository.findOwner(userId)).thenReturn(Optional.of(
                new HealthPassportRepository.StoredOwner(summary, null, null)));
        assertEquals(summary, service.save(userId, input).passport());
        var order = inOrder(repository, donors);
        order.verify(repository).lockUser(userId);
        order.verify(repository).save(userId, input);
        order.verify(donors).syncBloodGroup(userId, "O-");
    }

    @Test void cannotIssueBeforeSaving() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.issue(userId)).getStatusCode());
        verify(repository, never()).replaceToken(any(), any(), any());
    }

    @Test void rejectsMalformedAndMissingTokensWithoutDatabaseLookup() {
        assertThrows(ResponseStatusException.class, () -> service.emergency(null));
        assertThrows(ResponseStatusException.class, () -> service.emergency("invalid"));
        verifyNoInteractions(repository);
    }

    @Test void unknownTokenReturnsNotFound() {
        String token = tokens.generate();
        when(repository.findEmergency(tokens.hash(token))).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.emergency(token)).getStatusCode());
    }

    @Test void validTokenReturnsLimitedSummary() {
        String token = tokens.generate();
        var summary = new HealthPassport("B+", "Penicillin", "", "", "Demo contact", OffsetDateTime.now());
        when(repository.findEmergency(tokens.hash(token))).thenReturn(Optional.of(summary));
        assertEquals(summary, service.emergency(token));
    }

    @Test void revokeDeletesOnlyOwnersToken() {
        when(repository.lockPassport(userId)).thenReturn(true);
        service.revoke(userId);
        verify(repository).revokeToken(userId);
    }

    @Test void hashMatchesKnownSha256Vector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", tokens.hash("abc"));
    }
}
