package io.luck.AghsLabs.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A parsed ranked or tournament match won by at least one professional player. */
@Getter
@Setter
@AllArgsConstructor
@Builder
@Entity
@Table(name = "pro_match", schema = "public")
@NoArgsConstructor
public class ProMatch extends AssignedIdEntity<Long> {
    @Id
    @Column(name = "match_id")
    private Long matchId;
    @Column(name = "match_date", nullable = false)
    private Instant matchDate;

    @Override
    @Transient
    @JsonIgnore
    public Long getId() {
        return matchId;
    }
}
