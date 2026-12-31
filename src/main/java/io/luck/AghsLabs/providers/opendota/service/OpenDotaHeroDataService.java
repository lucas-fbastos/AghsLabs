package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.CacheConfig;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaHero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItemPopularity;
import org.jspecify.annotations.NonNull;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class OpenDotaHeroDataService {

    private final RestClient restClient;

    public OpenDotaHeroDataService(RestClient restClient) {
        this.restClient = restClient;
    }

    public Map<Long, OpenDotaHero> getAll() {
        return restClient.get()
                .uri("/constants/heroes")
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    @Cacheable(cacheNames = CacheConfig.HERO_ITEM_POPULARITY, unless = "#result == null")
    public OpenDotaItemPopularity getItemPopularity(@NonNull Long heroId) {
        return restClient.get()
                .uri("/heroes/{heroId}/itemPopularity", heroId)
                .retrieve()
                .body(OpenDotaItemPopularity.class);
    }
}
