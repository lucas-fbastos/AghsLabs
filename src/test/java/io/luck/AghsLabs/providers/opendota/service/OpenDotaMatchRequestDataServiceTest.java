package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.WebClientConfig;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenDotaMatchRequestDataServiceTest {

    private static final String REQUEST_URL = "https://api.opendota.test/api/request/42";

    private final RestClient.Builder builder =
            WebClientConfig.openDotaClientBuilder("https://api.opendota.test/api");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OpenDotaMatchRequestDataService service = new OpenDotaMatchRequestDataService(builder.build());

    @Test
    void requestMatchPostsAndReadsTheJobId() {
        server.expect(requestTo(REQUEST_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"job\":{\"jobId\":7}}", MediaType.APPLICATION_JSON));

        assertEquals(7L, service.requestMatch(42L).job().jobId());
        server.verify();
    }

    @Test
    void rejectedRequestKeepsTheOpenDotaStatus() {
        server.expect(requestTo(REQUEST_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        var exception = assertThrows(OpenDotaException.class, () -> service.requestMatch(42L));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void queuedJobIsRead() {
        server.expect(requestTo(REQUEST_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"42","type":"parse","timestamp":"2026-12-26T10:00:00.000Z","attempts":1,
                         "data":{"match_id":1},"next_attempt_time":null,"priority":0,"jobId":"42"}
                        """, MediaType.APPLICATION_JSON));

        var status = service.getRequestStatus(42L);

        assertEquals(42L, status.jobId());
        assertEquals(Instant.parse("2026-12-26T10:00:00Z"), status.timestamp());
    }

    @Test
    void finishedJobIsNull() {
        server.expect(requestTo(REQUEST_URL)).andRespond(withSuccess("null", MediaType.APPLICATION_JSON));

        assertNull(service.getRequestStatus(42L));
    }
}
