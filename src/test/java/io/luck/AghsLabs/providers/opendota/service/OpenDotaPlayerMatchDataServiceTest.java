package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.CacheConfig;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerRatio;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenDotaPlayerMatchDataServiceTest {

    @Test
    void comparisonCandidatesUseFullMatchesEndpointWithLimitAndProjection() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(allOf(
                        containsString("/players/42/matches"),
                        containsString("limit=3"),
                        not(containsString("significant")),
                        containsString("project=match_id"),
                        containsString("project=item_0"))))
                .andRespond(withSuccess("""
                        [{"match_id":99,"player_slot":0,"hero_id":7,"duration":1800,
                          "start_time":1700000000,"item_0":42}]
                        """, MediaType.APPLICATION_JSON));
        var service = new OpenDotaPlayerMatchDataService(builder.build());

        var result = service.getPlayerMatches(42L, 3);

        assertEquals(1, result.size());
        assertEquals(99L, result.getFirst().matchId());
        assertEquals(42L, result.getFirst().item0());
        server.verify();
    }

    @Test
    void allModesMatchesAskOpenDotaToIncludeTurbo() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(allOf(
                        containsString("/players/42/matches"),
                        containsString("limit=100"),
                        containsString("significant=0"),
                        containsString("project=match_id"),
                        containsString("project=radiant_win"),
                        containsString("project=last_hits"),
                        containsString("project=gold_per_min"),
                        containsString("project=xp_per_min"))))
                .andRespond(withSuccess("""
                        [{"match_id":99,"player_slot":128,"radiant_win":false,"game_mode":23,"xp_per_min":700}]
                        """, MediaType.APPLICATION_JSON));
        var service = new OpenDotaPlayerMatchDataService(builder.build());

        var result = service.getAllModesPlayerMatches(42L, 100);

        assertEquals(23, result.getFirst().gameMode());
        assertEquals(700, result.getFirst().xpPerMinute());
        assertEquals(true, result.getFirst().playerWon());
        server.verify();
    }

    @Test
    void recentWinsAskForParseStateAndLane() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(allOf(
                        containsString("/players/42/matches"), containsString("win=1"),
                        containsString("limit=20"), containsString("date=30"),
                        containsString("project=version"), containsString("project=lobby_type"),
                        containsString("project=lane_role"))))
                .andRespond(withSuccess("""
                        [{"match_id":99,"lobby_type":7,"version":22,"lane_role":3}]
                        """, MediaType.APPLICATION_JSON));

        var win = new OpenDotaPlayerMatchDataService(builder.build()).getRecentWins(42L, 20, 30).getFirst();

        assertEquals(22, win.version());
        assertEquals(3, win.laneRole());
        server.verify();
    }

    @Test
    void heroMatchesFilterByHeroAndPatchAndAskForTheModeFields() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(allOf(
                        containsString("/players/42/matches"), containsString("hero_id=7"),
                        containsString("patch=61"), containsString("limit=50"),
                        not(containsString("significant")),
                        containsString("project=lobby_type"), containsString("project=game_mode"),
                        containsString("project=player_slot"), containsString("project=leaver_status"))))
                .andRespond(withSuccess("""
                        [{"match_id":99,"player_slot":128,"lobby_type":0,"game_mode":22}]
                        """, MediaType.APPLICATION_JSON));

        var match = new OpenDotaPlayerMatchDataService(builder.build())
                .getPlayerHeroMatches(42L, 7L, 61, 50).getFirst();

        assertEquals(128, match.playerSlot());
        assertEquals(0, match.lobbyType());
        server.verify();
    }

    @Test
    void onlyTheAllModesRatioAsksOpenDotaToIncludeTurbo() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.opendota.test/api/players/42/wl"))
                .andRespond(withSuccess("{\"win\":1,\"lose\":2}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.opendota.test/api/players/42/wl?significant=0"))
                .andRespond(withSuccess("{\"win\":3,\"lose\":4}", MediaType.APPLICATION_JSON));
        var service = new OpenDotaPlayerMatchDataService(builder.build());

        assertEquals(new OpenDotaPlayerRatio("1", "2"), service.getPlayerRatio(42L));
        assertEquals(new OpenDotaPlayerRatio("3", "4"), service.getAllModesPlayerRatio(42L));
        server.verify();
    }

    @Test
    void matchDetailsMethodDeclaresSharedCache() throws Exception {
        Cacheable annotation = OpenDotaPlayerMatchDataService.class
                .getMethod("getMatchDetails", Long.class)
                .getAnnotation(Cacheable.class);

        assertNotNull(annotation);
        assertEquals(CacheConfig.MATCH_DETAILS, annotation.cacheNames()[0]);
    }

    @Test
    void latestWonMatchRequestsOneWinWithOnlyFeaturedFields() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.opendota.test/api/");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(allOf(
                        containsString("/players/42/matches"),
                        containsString("win=1"),
                        containsString("limit=1"),
                        containsString("project=match_id"),
                        containsString("project=hero_id"),
                        containsString("project=assists"))))
                .andRespond(withSuccess("""
                        [{"match_id":99,"player_slot":0,"radiant_win":true,"hero_id":7,
                          "start_time":1700000000,"duration":1800,"kills":4,"deaths":1,"assists":9}]
                        """, MediaType.APPLICATION_JSON));
        var service = new OpenDotaPlayerMatchDataService(builder.build());

        var result = service.getLatestWonMatch(42L);

        assertNotNull(result);
        assertEquals(99L, result.matchId());
        assertEquals(7L, result.heroId());
        assertEquals(true, result.playerWon());
        server.verify();
    }
}
