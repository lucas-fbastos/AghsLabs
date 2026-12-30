package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.OverviewPlayer;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerOverview;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaExceptionMapper;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.resource.exceptions.ResourceExceptionHandler;
import io.luck.AghsLabs.service.PlayerOverviewService;
import io.luck.AghsLabs.service.PlayerService;
import io.luck.AghsLabs.service.PlayerStatsCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlayerOverviewResourceTest {

    private final PlayerOverviewService service = mock(PlayerOverviewService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new PlayerResource(mock(PlayerService.class), service))
            .setControllerAdvice(new ResourceExceptionHandler(List.of(new OpenDotaExceptionMapper())))
            .build();

    @ParameterizedTest
    @ValueSource(strings = {
            "/player/0/overview", "/player/-1/overview", "/player/abc/overview",
            "/player/42/overview?matchLimit=0", "/player/42/overview?matchLimit=101",
            "/player/42/overview?matchLimit=abc"})
    void invalidParametersAreRejected(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    void matchLimitBoundsAreInclusive(int matchLimit) throws Exception {
        mvc.perform(get("/player/42/overview").param("matchLimit", "" + matchLimit)).andExpect(status().isOk());

        verify(service).getOverview(42L, matchLimit);
    }

    @Test
    void unknownPlayerIsNotFound() throws Exception {
        when(service.getOverview(42L, 20)).thenThrow(new ResourceNotFoundException("missing"));

        mvc.perform(get("/player/42/overview")).andExpect(status().isNotFound());
    }

    @Test
    void providerFailureIsBadGateway() throws Exception {
        when(service.getOverview(42L, 20))
                .thenThrow(new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE));

        mvc.perform(get("/player/42/overview")).andExpect(status().isBadGateway());
    }

    @Test
    void responseHasTheAgreedShapeWithExplicitNulls() throws Exception {
        var match = OpenDotaPlayerMatchCandidate.builder()
                .matchId(9L).startTime(1_797_332_770L).playerSlot(0).radiantWin(true).heroId(33L).gameMode(23)
                .kills(4).deaths(2).assists(10).duration(2_176).lastHits(209).goldPerMinute(393)
                .build();
        when(service.getOverview(42L, 20)).thenReturn(overview(List.of(match)));

        mvc.perform(get("/player/42/overview")).andExpect(status().isOk()).andExpect(content().json("""
                {
                  "player": {"accountId": 42, "personaName": "Persona", "name": null, "avatarFull": null,
                             "profileUrl": null, "countryCode": null, "rankTier": null, "leaderboardRank": null,
                             "pro": false, "teamName": null, "teamTag": null},
                  "lifetime": null,
                  "windowMatches": 1,
                  "currentStreak": {"type": "WIN", "count": 1, "atLeast": false, "highlight": false},
                  "recentForm": {"games": 1, "wins": 1, "losses": 0, "winRate": 1.0, "winRateDelta": null,
                                 "results": ["WIN"]},
                  "matches": [{"matchId": 9, "playerSlot": 0, "hero": {"id": 33, "localizedName": null, "image": null},
                               "result": "WIN", "gameMode": "TURBO", "startTime": 1797332770,
                               "durationSeconds": 2176, "kills": 4, "deaths": 2, "assists": 10, "kda": 7.0,
                               "goldPerMinute": 393, "xpPerMinute": null, "lastHits": 209,
                               "heroStreak": {"type": "WIN", "count": 1, "atLeast": false, "highlight": false}}],
                  "bestHeroesMinGames": 5,
                  "bestHeroes": [],
                  "favoriteHeroes": [{"hero": {"id": 33, "localizedName": null, "image": null}, "games": 1,
                                      "wins": 1, "losses": 0, "winRate": 1.0, "kda": 7.0,
                                      "currentStreak": {"type": "WIN", "count": 1, "atLeast": false,
                                                        "highlight": false}}],
                  "records": {
                    "longestWinStreak": {"value": 1, "atLeast": false, "match": %1$s},
                    "mostKills": {"value": 4, "atLeast": false, "match": %1$s},
                    "bestKda": {"value": 7.0, "atLeast": false, "match": %1$s},
                    "longestMatch": {"value": 2176, "atLeast": false, "match": %1$s}
                  },
                  "averages": {"kills": 4.0, "deaths": 2.0, "assists": 10.0, "kda": 7.0, "goldPerMinute": 393.0,
                               "xpPerMinute": null, "lastHits": 209.0, "durationSeconds": 2176}
                }
                """.formatted("""
                {"matchId": 9, "hero": {"id": 33, "localizedName": null, "image": null}, "result": "WIN",
                 "startTime": 1797332770, "kills": 4, "deaths": 2, "assists": 10}
                """), JsonCompareMode.STRICT));
    }

    @Test
    void emptyHistoryKeepsEveryField() throws Exception {
        when(service.getOverview(42L, 20)).thenReturn(overview(List.of()));

        mvc.perform(get("/player/42/overview")).andExpect(status().isOk()).andExpect(content().json("""
                {"windowMatches": 0, "lifetime": null, "currentStreak": null, "recentForm": null, "matches": [],
                 "bestHeroes": [], "favoriteHeroes": [],
                 "records": {"longestWinStreak": null, "mostKills": null, "bestKda": null, "longestMatch": null},
                 "averages": {"kills": null, "deaths": null, "assists": null, "kda": null, "goldPerMinute": null,
                              "xpPerMinute": null, "lastHits": null, "durationSeconds": null}}
                """));
    }

    private PlayerOverview overview(List<OpenDotaPlayerMatchCandidate> rows) {
        var player = OverviewPlayer.builder().accountId(42L).personaName("Persona").build();
        return new PlayerStatsCalculator().calculate(player, null, rows, Map.of(), 20);
    }
}
