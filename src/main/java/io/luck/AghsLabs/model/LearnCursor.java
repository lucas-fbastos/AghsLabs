package io.luck.AghsLabs.model;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The last pro win of a page; the next page starts after it. Stored wins come first, then those on OpenDota. */
public sealed interface LearnCursor {

    /** Digits only and short enough to always fit a long. */
    Pattern FORMAT = Pattern.compile("s-([0-9]{1,18})-([0-9]{1,18})|o-([0-9]{1,18})");

    /** Before every stored win. */
    Stored FIRST_STORED = new Stored(0, 0);
    /** Newer than any match, as OpenDota lists the newest first. */
    OnOpenDota FIRST_ON_OPENDOTA = new OnOpenDota(999_999_999_999_999_999L);

    static LearnCursor parse(String value) {
        Matcher matcher = FORMAT.matcher(value);
        if (!matcher.matches()) throw new BadRequestException("cursor is not valid");
        if (matcher.group(3) != null) return new OnOpenDota(Long.parseLong(matcher.group(3)));
        return new Stored(Long.parseLong(matcher.group(1)), Long.parseLong(matcher.group(2)));
    }

    static LearnCursor after(ProMatchPlayer entry) {
        return new Stored(entry.getId().getMatchId(), entry.getId().getProPlayerId());
    }

    record Stored(long matchId, long proPlayerId) implements LearnCursor {
        @Override
        public String toString() {
            return "s-" + matchId + "-" + proPlayerId;
        }
    }

    record OnOpenDota(long matchId) implements LearnCursor {
        @Override
        public String toString() {
            return "o-" + matchId;
        }
    }
}
