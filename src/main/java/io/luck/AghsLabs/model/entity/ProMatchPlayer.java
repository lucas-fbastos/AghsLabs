package io.luck.AghsLabs.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** The hero a professional player won a stored match with. */
@Getter
@Entity
@Table(name = "pro_match_player", schema = "public", indexes = {
        @Index(name = "idx_pro_match_player_hero", columnList = "hero_id"),
        @Index(name = "idx_pro_match_player_position", columnList = "position"),
        @Index(name = "idx_pro_match_player_pro_player", columnList = "pro_player_id")
})
@NoArgsConstructor
public class ProMatchPlayer extends AssignedIdEntity<ProMatchPlayer.Key> {

    @EmbeddedId
    private Key id;

    @Column(name = "hero_id", nullable = false)
    private Long heroId;

    /** 1 (carry) to 5 (dedicated support), as played in this match. */
    @Column(name = "position")
    private Integer position;

    // Read-only views of the ID columns, so a row can be inserted without loading what it points to.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "match_id", insertable = false, updatable = false)
    private ProMatch proMatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pro_player_id", insertable = false, updatable = false)
    private ProPlayer proPlayer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hero_id", insertable = false, updatable = false)
    private Hero hero;

    public ProMatchPlayer(Long matchId, Long proPlayerId, Long heroId, Integer position) {
        this.id = new Key(matchId, proPlayerId);
        this.heroId = heroId;
        this.position = position;
    }

    @Getter
    @Embeddable
    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Key implements Serializable {
        @Column(name = "match_id")
        private Long matchId;
        @Column(name = "pro_player_id")
        private Long proPlayerId;
    }
}
