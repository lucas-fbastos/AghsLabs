package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayer;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerDataService;
import io.luck.AghsLabs.repository.PatchRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlayerServiceTest {

    private final OpenDotaPlayerDataService provider = mock(OpenDotaPlayerDataService.class);
    private final PlayerService service = new PlayerService(
            mock(HeroService.class), mock(PatchRepository.class), provider);

    @Test
    void missingProfileIsReportedAsNotFound() {
        when(provider.getById(42L)).thenReturn(new OpenDotaPlayer(null, null, null, null, null, null));

        assertThrows(ResourceNotFoundException.class, () -> service.getPlayerById(42L));
    }

    @Test
    void emptyProfileDoesNotFail() {
        var profile = new OpenDotaPlayer.Profile(42L, null, null, null, null, null, null, null, null, null,
                null, null, null, null);
        when(provider.getById(42L)).thenReturn(new OpenDotaPlayer(null, null, null, null, null, profile));

        assertFalse(service.getPlayerById(42L).isPlus());
    }

    @Test
    void emptyResponseIsReportedAsNotFound() {
        when(provider.getById(42L)).thenReturn(null);

        assertThrows(ResourceNotFoundException.class, () -> service.getPlayerById(42L));
    }
}
