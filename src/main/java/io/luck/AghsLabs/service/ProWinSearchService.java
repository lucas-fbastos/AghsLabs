package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.LearnCursor;
import io.luck.AghsLabs.model.ProWinFilter;
import io.luck.AghsLabs.model.dtos.LearnProMatchPage;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

/** Pages through pro wins: the stored ones, then those of the chosen player on OpenDota. */
@Service
public class ProWinSearchService {

    static final int PAGE_SIZE = LearnService.SAMPLE_SIZE;
    /** One more than a page, to know whether another follows. */
    private static final PageRequest PAGE = PageRequest.of(0, PAGE_SIZE + 1);

    private final ProMatchPlayerRepository proMatchPlayerRepository;
    private final ProPlayerRepository proPlayerRepository;
    private final LearnService learnService;
    private final OlderProWinsService olderProWinsService;

    public ProWinSearchService(ProMatchPlayerRepository proMatchPlayerRepository,
                               ProPlayerRepository proPlayerRepository,
                               LearnService learnService,
                               OlderProWinsService olderProWinsService) {
        this.proMatchPlayerRepository = proMatchPlayerRepository;
        this.proPlayerRepository = proPlayerRepository;
        this.learnService = learnService;
        this.olderProWinsService = olderProWinsService;
    }

    public LearnProMatchPage search(ProWinFilter filter) {
        requireKnownPlayer(filter);
        return toPage(findStored(filter, LearnCursor.FIRST_STORED));
    }

    /** @param cursor null to continue after the first page, which without a player is what the learn page starts with */
    public LearnProMatchPage more(ProWinFilter filter, @Nullable LearnCursor cursor) {
        requireKnownPlayer(filter);
        LearnCursor from = cursor != null ? cursor : findStored(filter, LearnCursor.FIRST_STORED).next();
        return toPage(switch (from) {
            case null -> new Wins(List.of(), null);
            case LearnCursor.Stored stored -> findStored(filter, stored);
            case LearnCursor.OnOpenDota onOpenDota -> {
                if (!filter.hasProPlayer()) throw new BadRequestException("This cursor needs a proPlayerId");
                yield olderProWinsService.find(filter, onOpenDota);
            }
        });
    }

    private void requireKnownPlayer(ProWinFilter filter) {
        if (filter.hasProPlayer() && !proPlayerRepository.existsById(filter.proPlayerId()))
            throw new ResourceNotFoundException("Professional player " + filter.proPlayerId() + " was not found");
    }

    private Wins findStored(ProWinFilter filter, LearnCursor.Stored from) {
        List<ProMatchPlayer> found = proMatchPlayerRepository.findPage(filter.position(), filter.heroId(),
                filter.proPlayerId(), from.matchId(), from.proPlayerId(), PAGE);
        if (found.size() > PAGE_SIZE) {
            List<ProMatchPlayer> page = found.subList(0, PAGE_SIZE);
            return new Wins(page, LearnCursor.after(page.getLast()));
        }
        return new Wins(found, filter.hasProPlayer() ? LearnCursor.FIRST_ON_OPENDOTA : null);
    }

    private LearnProMatchPage toPage(Wins wins) {
        return LearnProMatchPage.builder()
                .matches(learnService.toProMatches(wins.entries()))
                .next(wins.next() == null ? null : wins.next().toString())
                .build();
    }

    record Wins(List<ProMatchPlayer> entries, @Nullable LearnCursor next) {}
}
