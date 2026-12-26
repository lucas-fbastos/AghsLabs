package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.CacheConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenDotaPlayerMatchCacheTest {

    @Test
    void comparisonAndAllModesMatchesAreCachedSeparately() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(not(containsString("significant"))))
                .andRespond(withSuccess("[{\"match_id\":1}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("significant=0")))
                .andRespond(withSuccess("[{\"match_id\":2}]", MediaType.APPLICATION_JSON));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(CacheConfig.class);
            context.registerBean(OpenDotaPlayerMatchDataService.class,
                    () -> new OpenDotaPlayerMatchDataService(builder.build()));
            context.refresh();
            var service = context.getBean(OpenDotaPlayerMatchDataService.class);

            for (int i = 0; i < 2; i++) {
                assertEquals(1L, service.getPlayerMatches(42L, 100).getFirst().matchId());
                assertEquals(2L, service.getAllModesPlayerMatches(42L, 100).getFirst().matchId());
            }
        }
        server.verify();
    }
}
