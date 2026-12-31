package io.luck.AghsLabs.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;

/** A match a player saved for later. It can be any match, also one they did not play. */
@Getter
@Entity
@Table(name = "liked_matches", schema = "public")
@NoArgsConstructor
public class LikedMatch extends AssignedIdEntity<LikedMatch.Key> {

    @EmbeddedId
    private Key id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public LikedMatch(Long accountId, Long matchId, Instant createdAt) {
        this.id = new Key(accountId, matchId);
        this.createdAt = createdAt;
    }

    /** Neither is a foreign key: accounts are not stored until there is a real login, and matches never are. */
    @Getter
    @Embeddable
    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Key implements Serializable {
        @Column(name = "account_id")
        private Long accountId;
        @Column(name = "match_id")
        private Long matchId;
    }
}
