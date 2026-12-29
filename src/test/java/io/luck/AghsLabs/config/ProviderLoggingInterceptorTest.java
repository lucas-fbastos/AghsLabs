package io.luck.AghsLabs.config;

import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProviderLoggingInterceptorTest {

    private final Logger logger = Logger.getLogger(ProviderLoggingInterceptor.class.getName());
    private final List<String> lines = new ArrayList<>();
    private final Handler handler = new Handler() {
        @Override
        public void publish(LogRecord entry) {
            lines.add(entry.getLevel() + " " + entry.getMessage());
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
    };

    @BeforeEach
    void listen() {
        logger.addHandler(handler);
    }

    @AfterEach
    void stopListening() {
        logger.removeHandler(handler);
    }

    @Test
    void requestAndResponseAreLoggedWithoutTheQuery() {
        search(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertEquals(List.of("INFO OpenDota request: GET /api/search",
                "INFO OpenDota response: GET /api/search 200"), lines);
    }

    @Test
    void errorStatusIsLoggedLikeAnyOther() {
        assertThrows(OpenDotaException.class, () -> search(withStatus(HttpStatus.NOT_FOUND)));

        assertEquals(List.of("INFO OpenDota request: GET /api/search",
                "INFO OpenDota response: GET /api/search 404"), lines);
    }

    @Test
    void missingResponseIsAWarning() {
        assertThrows(OpenDotaException.class, () -> search(withException(new IOException("timeout"))));

        assertEquals(List.of("INFO OpenDota request: GET /api/search",
                "WARNING OpenDota response: GET /api/search no response"), lines);
    }

    private void search(ResponseCreator answer) {
        RestClient.Builder builder = WebClientConfig.openDotaClientBuilder("https://api.opendota.test/api");
        MockRestServiceServer.bindTo(builder).build()
                .expect(requestTo("https://api.opendota.test/api/search?q=secret")).andRespond(answer);
        builder.build().get().uri("/search?q=secret").retrieve().body(String.class);
    }
}
