package io.luck.AghsLabs.config;

import io.luck.AghsLabs.service.MatchParseService;
import io.luck.AghsLabs.service.ProMatchEngine;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@Profile({"prod","dev","local"})
public class SchedulingConfig {

    private final ProMatchEngine proMatchEngine;
    private final MatchParseService matchParseService;

    public SchedulingConfig(ProMatchEngine proMatchEngine, MatchParseService matchParseService) {
        this.proMatchEngine = proMatchEngine;
        this.matchParseService = matchParseService;
    }

    /** The delay starts when a run ends, so runs never overlap. */
    @Scheduled(initialDelayString = "${pro-match-engine.initial-delay}",
            fixedDelayString = "${pro-match-engine.interval}")
    public void collectProMatches() {
        proMatchEngine.run();
    }

    @Scheduled(fixedDelayString = "${match-parse.check-delay}")
    public void checkMatchParses() {
        matchParseService.checkNext();
    }
}
