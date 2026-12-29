package io.luck.AghsLabs.model.entity;

import io.luck.AghsLabs.model.Enums.LearningRole;
import io.luck.AghsLabs.model.Enums.LearningType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;

/** A hero or a role that can be learned. Each one is stored once and shared by every player learning it. */
@Getter
@Entity
@Table(name = "learning", schema = "public")
@Check(name = "learning_matches_type", constraints = "(type = 'HERO' and hero_id is not null and role is null)"
        + " or (type = 'ROLE' and role is not null and hero_id is null)")
@NoArgsConstructor
public class Learning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "learning_id")
    private Long learningId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private LearningType type;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hero_id", unique = true)
    private Hero hero;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", unique = true)
    private LearningRole role;

    public static Learning ofHero(Hero hero) {
        var learning = new Learning();
        learning.type = LearningType.HERO;
        learning.hero = hero;
        return learning;
    }

    public static Learning ofRole(LearningRole role) {
        var learning = new Learning();
        learning.type = LearningType.ROLE;
        learning.role = role;
        return learning;
    }
}
