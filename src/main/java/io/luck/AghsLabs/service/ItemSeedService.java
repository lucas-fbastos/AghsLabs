package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.entity.Item;
import io.luck.AghsLabs.model.entity.ItemAbility;
import io.luck.AghsLabs.model.entity.ItemAttribute;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItem;
import io.luck.AghsLabs.repository.ItemAbilityRepository;
import io.luck.AghsLabs.repository.ItemAttributeRepository;
import io.luck.AghsLabs.repository.ItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ItemSeedService {

    private final ItemRepository itemRepository;
    private final ItemAttributeRepository itemAttributeRepository;
    private final ItemAbilityRepository itemAbilityRepository;

    public ItemSeedService(ItemRepository itemRepository, ItemAttributeRepository itemAttributeRepository,
                           ItemAbilityRepository itemAbilityRepository) {
        this.itemRepository = itemRepository;
        this.itemAttributeRepository = itemAttributeRepository;
        this.itemAbilityRepository = itemAbilityRepository;
    }

    @Transactional
    public void seedItems(Collection<OpenDotaItem> openDotaItems) {
        List<Item> items = openDotaItems.stream()
                .map(openDotaItem -> Item.builder()
                        .itemId(openDotaItem.id())
                        .name(openDotaItem.displayName())
                        .cost(openDotaItem.cost())
                        .image(openDotaItem.img())
                        .cd(openDotaItem.cooldown())
                        .charges(openDotaItem.charges())
                        .created(Boolean.TRUE.equals(openDotaItem.created()))
                        .attributes(List.of())
                        .quality(openDotaItem.quality())
                        .notes(openDotaItem.notes())
                        .lore(openDotaItem.lore())
                        .build())
                .toList();

        Map<Long, Item> itemsById = itemRepository.saveAll(items).stream()
                .collect(Collectors.toMap(Item::getItemId, item -> item));

        List<ItemAttribute> attributes = openDotaItems.stream()
                .flatMap(openDotaItem -> openDotaItem.attributes().stream()
                        .map(attribute -> ItemAttribute.builder()
                                .key(attribute.key())
                                .header(attribute.display() != null ? attribute.display() : attribute.header())
                                .value(attribute.value())
                                .footer(attribute.footer())
                                .item(itemsById.get(openDotaItem.id()))
                                .build()))
                .toList();

        itemAttributeRepository.saveAll(attributes);
    }

    /** Separate from the items, so a database that already has them gets their abilities too. */
    @Transactional
    public void seedAbilities(Collection<OpenDotaItem> openDotaItems) {
        List<OpenDotaItem> itemsWithAbilities = openDotaItems.stream()
                .filter(openDotaItem -> openDotaItem.abilities() != null)
                .toList();
        Map<Long, Item> itemsById = itemRepository
                .findAllById(itemsWithAbilities.stream().map(OpenDotaItem::id).toList()).stream()
                .collect(Collectors.toMap(Item::getItemId, item -> item));

        List<ItemAbility> abilities = itemsWithAbilities.stream()
                .filter(openDotaItem -> itemsById.containsKey(openDotaItem.id()))
                .flatMap(openDotaItem -> openDotaItem.abilities().stream()
                        .map(ability -> ItemAbility.builder()
                                .type(ability.type())
                                .title(ability.title())
                                .description(ability.description())
                                .item(itemsById.get(openDotaItem.id()))
                                .build()))
                .toList();

        itemAbilityRepository.saveAll(abilities);
    }
}
