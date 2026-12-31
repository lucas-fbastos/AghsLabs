package io.luck.AghsLabs.model;

import org.jspecify.annotations.Nullable;

/** Which pro wins to look for. {@value #ANY} leaves a value out; real positions and IDs are positive. */
public record ProWinFilter(int position, long heroId, long proPlayerId) {

    public static final int ANY = 0;

    public static ProWinFilter of(@Nullable Integer position, @Nullable Long heroId, @Nullable Long proPlayerId) {
        return new ProWinFilter(position == null ? ANY : position, heroId == null ? ANY : heroId,
                proPlayerId == null ? ANY : proPlayerId);
    }

    public boolean hasProPlayer() {
        return proPlayerId != ANY;
    }
}
