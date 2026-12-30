package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.model.dtos.LearnPlayerMatches;
import io.luck.AghsLabs.resource.exceptions.ResourceExceptionHandler;
import io.luck.AghsLabs.service.LearnService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LearnResourceTest {

    private final LearnService service = mock(LearnService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LearnResource(service))
            .setControllerAdvice(new ResourceExceptionHandler(List.of()))
            .build();

    @ParameterizedTest
    @ValueSource(strings = {"", "?position=1&heroId=2", "?position=0", "?position=6", "?heroId=0", "?position=mid"})
    void invalidParametersAreRejected(String query) throws Exception {
        mvc.perform(get("/learn/pro-matches" + query)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void emptyResultIsNotAnError() throws Exception {
        mvc.perform(get("/learn/pro-matches?position=5")).andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(service).getProMatchesByPosition(5);

        mvc.perform(get("/learn/pro-matches?heroId=8")).andExpect(status().isOk());
        verify(service).getProMatchesByHero(8L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/1/matches", "/1/matches?heroId=0", "/0/matches?heroId=2", "/-1/matches?heroId=2",
            "/me/matches?heroId=2", "/1/matches?heroId=axe"})
    void invalidPlayerMatchParametersAreRejected(String path) throws Exception {
        mvc.perform(get("/learn/players" + path)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void playerMatchesSayWhichPatchTheyAreFrom() throws Exception {
        when(service.getPlayerMatches(1L, 2L)).thenReturn(
                LearnPlayerMatches.builder().patch("7.41").olderPatch(true).matches(List.of()).build());

        mvc.perform(get("/learn/players/1/matches?heroId=2")).andExpect(status().isOk())
                .andExpect(content().json("{\"patch\":\"7.41\",\"olderPatch\":true,\"matches\":[]}"));
    }
}
