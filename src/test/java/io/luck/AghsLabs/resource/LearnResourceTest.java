package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.QuotaReservedException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.LearnCursor;
import io.luck.AghsLabs.model.ProWinFilter;
import io.luck.AghsLabs.model.dtos.LearnPlayerMatches;
import io.luck.AghsLabs.model.dtos.LearnProMatchPage;
import io.luck.AghsLabs.resource.exceptions.ResourceExceptionHandler;
import io.luck.AghsLabs.service.LearnService;
import io.luck.AghsLabs.service.ProWinSearchService;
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
    private final ProWinSearchService search = mock(ProWinSearchService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LearnResource(service, search))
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
    @ValueSource(strings = {"", "?proPlayerId=1", "?position=0", "?position=6", "?heroId=0", "?heroId=-1",
            "?position=1&proPlayerId=0", "?position=1&proPlayerId=1 OR 1=1", "?heroId=axe"})
    void invalidSearchFiltersAreRejected(String query) throws Exception {
        mvc.perform(get("/learn/pro-matches/search" + query)).andExpect(status().isBadRequest());
        mvc.perform(get("/learn/pro-matches/more" + query)).andExpect(status().isBadRequest());

        verifyNoInteractions(search);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x", "s-1", "s-1-2-3", "o-", "o--1", "o-1234567890123456789", "o-1;DROP TABLE hero",
            "s-1-\u0663"})
    void invalidCursorsAreRejected(String cursor) throws Exception {
        mvc.perform(get("/learn/pro-matches/more").param("position", "1").param("cursor", cursor))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(search);
    }

    @Test
    void searchAndMorePassTheirFiltersOn() throws Exception {
        var page = LearnProMatchPage.builder().matches(List.of()).next("o-9").build();
        when(search.search(new ProWinFilter(2, 8, 7))).thenReturn(page);
        when(search.more(new ProWinFilter(0, 8, 0), new LearnCursor.Stored(1, 2))).thenReturn(page);

        mvc.perform(get("/learn/pro-matches/search?position=2&heroId=8&proPlayerId=7")).andExpect(status().isOk())
                .andExpect(content().json("{\"matches\":[],\"next\":\"o-9\"}"));
        mvc.perform(get("/learn/pro-matches/more?heroId=8&cursor=s-1-2")).andExpect(status().isOk())
                .andExpect(content().json("{\"next\":\"o-9\"}"));
        mvc.perform(get("/learn/pro-matches/more?heroId=8")).andExpect(status().isOk());
        verify(search).more(new ProWinFilter(0, 8, 0), null);
    }

    @Test
    void unknownPlayersAndASpentQuotaHaveTheirOwnStatus() throws Exception {
        var filter = new ProWinFilter(1, 0, 7);
        when(search.search(filter)).thenThrow(new ResourceNotFoundException("unknown"));
        when(search.more(filter, null)).thenThrow(new QuotaReservedException("later"));

        mvc.perform(get("/learn/pro-matches/search?position=1&proPlayerId=7")).andExpect(status().isNotFound());
        mvc.perform(get("/learn/pro-matches/more?position=1&proPlayerId=7")).andExpect(status().isTooManyRequests());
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
