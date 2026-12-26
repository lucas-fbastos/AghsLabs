package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.WebClientConfig;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class OpenDotaPlayerDataServiceTest {

    private static final String PLAYER_URL = "https://api.opendota.test/api/players/42";

    private final RestClient.Builder builder =
            WebClientConfig.openDotaClientBuilder("https://api.opendota.test/api");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OpenDotaPlayerDataService service = new OpenDotaPlayerDataService(builder.build());

    @Test
    void errorResponsesKeepTheOpenDotaStatus() {
        server.expect(requestTo(PLAYER_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        var exception = assertThrows(OpenDotaException.class, () -> service.getById(42L));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void connectionFailuresHaveNoStatus() {
        server.expect(requestTo(PLAYER_URL)).andRespond(withException(new IOException("offline")));

        var exception = assertThrows(OpenDotaException.class, () -> service.getById(42L));

        assertNull(exception.getStatusCode());
        assertInstanceOf(IOException.class, exception.getCause());
    }
}
