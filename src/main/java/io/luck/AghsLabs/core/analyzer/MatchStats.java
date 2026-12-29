package io.luck.AghsLabs.core.analyzer;

import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public final class MatchStats {

    private MatchStats() {}

    public static Double kda(OpenDotaPlayerMatchCandidate match) {
        return totalKda(List.of(match));
    }

    /** Matches missing kills, deaths or assists are skipped; null when none is left. */
    public static Double totalKda(List<OpenDotaPlayerMatchCandidate> matches) {
        boolean found = false;
        long takedowns = 0;
        long deaths = 0;
        for (OpenDotaPlayerMatchCandidate match : matches) {
            if (match.kills() == null || match.deaths() == null || match.assists() == null) continue;
            found = true;
            takedowns += match.kills() + match.assists();
            deaths += match.deaths();
        }
        return found ? (double) takedowns / Math.max(1, deaths) : null;
    }

    public static Double round(Double value, int decimals) {
        return value == null ? null
                : BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }
}
