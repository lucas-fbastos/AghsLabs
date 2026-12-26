package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.config.WebClientConfig;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaExceptionMapper;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerDataService;
import io.luck.AghsLabs.repository.PatchRepository;
import io.luck.AghsLabs.resource.exceptions.ResourceExceptionHandler;
import io.luck.AghsLabs.service.HeroService;
import io.luck.AghsLabs.service.PlayerOverviewService;
import io.luck.AghsLabs.service.PlayerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
import java.util.List;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlayerResourceTest {

    @ParameterizedTest
    @CsvSource({"404,404", "401,502", "429,502", "500,502", "503,502"})
    void openDotaStatusIsMappedWithoutExposingTheProvider(int openDotaStatus, int expectedStatus) throws Exception {
        mvcWithOpenDotaResponse(withStatus(HttpStatus.valueOf(openDotaStatus))).perform(get("/player/42"))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.message").value(not(containsStringIgnoringCase("opendota"))));
    }

    @Test
    void unreachableOpenDotaIsBadGateway() throws Exception {
        mvcWithOpenDotaResponse(withException(new IOException("offline"))).perform(get("/player/42"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void unreadableOpenDotaResponseIsBadGateway() throws Exception {
        mvcWithOpenDotaResponse(withSuccess("not json", MediaType.APPLICATION_JSON)).perform(get("/player/42"))
                .andExpect(status().isBadGateway());
    }

    private MockMvc mvcWithOpenDotaResponse(ResponseCreator response) {
        var builder = WebClientConfig.openDotaClientBuilder("https://api.opendota.test/api");
        MockRestServiceServer.bindTo(builder).build()
                .expect(requestTo("https://api.opendota.test/api/players/42"))
                .andRespond(response);
        var playerService = new PlayerService(mock(HeroService.class), mock(PatchRepository.class),
                new OpenDotaPlayerDataService(builder.build()));
        return MockMvcBuilders.standaloneSetup(new PlayerResource(playerService, mock(PlayerOverviewService.class)))
                .setControllerAdvice(new ResourceExceptionHandler(List.of(new OpenDotaExceptionMapper())))
                .build();
    }
}
