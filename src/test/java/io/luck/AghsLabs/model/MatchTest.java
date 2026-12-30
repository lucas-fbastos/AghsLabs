package io.luck.AghsLabs.model;

import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchTest {

    @ParameterizedTest(name = "lobby {0}, mode {1}")
    @CsvSource({
            // lobby, mode, pro, unranked, learner
            "1, 2, true, false, true",
            "2, 2, true, false, true",
            "7, 22, true, false, true",
            "7, , true, false, true",
            "0, 22, false, true, true",
            "0, , false, true, true",
            "0, 23, false, false, false",
            "12, 19, false, false, false",
            ", 22, false, false, false",
            ", , false, false, false",
    })
    void predicatesFollowLobbyAndMode(Integer lobby, Integer mode, boolean pro, boolean unranked, boolean learner) {
        var match = OpenDotaPlayerMatchCandidate.builder().lobbyType(lobby).gameMode(mode).build();

        assertEquals(pro, Match.PRO_MATCH.test(match));
        assertEquals(unranked, Match.UNRANKED_MATCH.test(match));
        assertEquals(learner, Match.LEARNER_MATCH.test(match));
    }
}
