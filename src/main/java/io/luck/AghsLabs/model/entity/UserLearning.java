package io.luck.AghsLabs.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;

/** Something a player is learning. A player can learn several heroes and roles at once. */
@Getter
@Entity
@Table(name = "user_learning", schema = "public")
@NoArgsConstructor
public class UserLearning extends AssignedIdEntity<UserLearning.Key> {

    @EmbeddedId
    private Key id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    // A read-only view of the ID column, so a row can be inserted without loading what it points to.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "learning_id", insertable = false, updatable = false)
    private Learning learning;

    public UserLearning(Long accountId, Long learningId, Instant createdAt) {
        this.id = new Key(accountId, learningId);
        this.createdAt = createdAt;
    }

    @Getter
    @Embeddable
    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Key implements Serializable {
        /** Not a foreign key yet: accounts are not stored until there is a real login. */
        @Column(name = "account_id")
        private Long accountId;
        @Column(name = "learning_id")
        private Long learningId;
    }
}
