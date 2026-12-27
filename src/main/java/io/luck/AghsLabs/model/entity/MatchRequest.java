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

/** The latest OpenDota parse job requested for a match. */
@Getter
@Setter
@AllArgsConstructor
@Builder
@Entity
@Table(name="match_request",schema = "public")
@NoArgsConstructor
public class MatchRequest extends AssignedIdEntity<Long> {
    @Id
    @Column(name="match_id")
    private Long matchId;
    @Column(name="job_id", nullable = false)
    private Long jobId;

    @Override
    @Transient
    @JsonIgnore
    public Long getId() {
        return matchId;
    }
}
