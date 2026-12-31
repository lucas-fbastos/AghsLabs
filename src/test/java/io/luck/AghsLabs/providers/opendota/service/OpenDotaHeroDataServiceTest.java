package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.WebClientConfig;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenDotaHeroDataServiceTest {

    private static final String ITEMS_URL = "https://api.opendota.test/api/heroes/1/itemPopularity";

    private final RestClient.Builder builder =
            WebClientConfig.openDotaClientBuilder("https://api.opendota.test/api");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OpenDotaHeroDataService service = new OpenDotaHeroDataService(builder.build());

    @Test
    void readsTheItemCountsOfEveryPhase() {
        server.expect(requestTo(ITEMS_URL)).andRespond(withSuccess("""
                {"start_game_items": {"16": 209, "44": 84}, "early_game_items": {"29": 102},
                 "mid_game_items": {"145": 100}, "late_game_items": {}}
                """, MediaType.APPLICATION_JSON));

        var popularity = service.getItemPopularity(1L);

        assertEquals(Map.of(16L, 209, 44L, 84), popularity.startGameItems());
        assertEquals(Map.of(29L, 102), popularity.earlyGameItems());
        assertEquals(Map.of(145L, 100), popularity.midGameItems());
        assertEquals(Map.of(), popularity.lateGameItems());
    }

    @Test
    void errorResponsesKeepTheOpenDotaStatus() {
        server.expect(requestTo(ITEMS_URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        var exception = assertThrows(OpenDotaException.class, () -> service.getItemPopularity(1L));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exception.getStatusCode());
    }
}
