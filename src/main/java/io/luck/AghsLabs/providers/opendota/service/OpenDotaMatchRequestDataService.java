package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequest;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequestStatus;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class OpenDotaMatchRequestDataService {

    private final RestClient restClient;

    public OpenDotaMatchRequestDataService(RestClient restClient) {
        this.restClient = restClient;
    }

    public OpenDotaMatchRequest requestMatch(@NonNull Long matchId) {
        return restClient.post()
                .uri("/request/{matchId}", matchId)
                .retrieve()
                .body(OpenDotaMatchRequest.class);
    }

    /** Null once the job left OpenDota's queue, whether the parse succeeded or failed. */
    public @Nullable OpenDotaMatchRequestStatus getRequestStatus(@NonNull Long jobId) {
        return restClient.get()
                .uri("/request/{jobId}", jobId)
                .retrieve()
                .body(OpenDotaMatchRequestStatus.class);
    }
}
