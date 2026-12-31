package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemAbilityDetails;
import io.luck.AghsLabs.model.entity.Item;
import io.luck.AghsLabs.model.entity.ItemAbility;
import io.luck.AghsLabs.model.entity.ItemAttribute;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemMapperTest {

    @Test
    void detailsShowReadableAttributesAndLeaveOutInternalOnes() {
        var item = Item.builder().itemId(147L).name("Manta Style").cost(4550).cd(34)
                .attributes(List.of(
                        ItemAttribute.builder().key("bonus_strength").header("+ {value} Strength").value("10").build(),
                        ItemAttribute.builder().key("bonus_speed").header("+ {value}% Movement Speed").value("6").build(),
                        ItemAttribute.builder().key("vision_radius").value("1000").build()))
                .abilities(List.of(ItemAbility.builder()
                        .type("active").title("Mirror Image").description("Creates 2 images.").build()))
                .build();

        var details = ItemMapper.toDetails(item);

        assertEquals("Manta Style", details.name());
        assertEquals(4550, details.cost());
        assertEquals(34, details.cooldown());
        assertEquals(List.of("+ 10 Strength", "+ 6% Movement Speed"), details.attributes());
        assertEquals(List.of(new ItemAbilityDetails("active", "Mirror Image", "Creates 2 images.")),
                details.abilities());
    }

    @Test
    void detailsOfAnItemWithoutAttributesAndAbilitiesHaveEmptyLists() {
        var details = ItemMapper.toDetails(Item.builder().itemId(1L).build());

        assertEquals(List.of(), details.attributes());
        assertEquals(List.of(), details.abilities());
    }
}
