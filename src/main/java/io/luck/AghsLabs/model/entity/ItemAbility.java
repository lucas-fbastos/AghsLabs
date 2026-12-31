package io.luck.AghsLabs.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

/** What an item does, such as its active or passive effect. An item can have none or several. */
@Setter
@Getter
@Entity
@AllArgsConstructor
@Builder
@Table(name="item_ability",schema = "public")
@NoArgsConstructor
public class ItemAbility {
    @Id
    @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    private String type;
    private String title;
    @Column(columnDefinition="TEXT")
    private String description;
    @ManyToOne
    @JoinColumn(name="itemId", nullable=false)
    @JsonIgnore
    private Item item;
}
