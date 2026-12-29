package io.luck.AghsLabs.config;

import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;

import java.io.IOException;

@Configuration
public class WebClientConfig {

    private final String apiUrl;

    public WebClientConfig(@Value("${external-api.url}") String apiUrl) {
        this.apiUrl = apiUrl;
    }

    @Bean
    public RestClient restClient(OpenDotaQuota quota) {
        return openDotaClientBuilder(apiUrl)
                .requestInterceptor((request, body, execution) -> {
                    var response = execution.execute(request, body);
                    quota.record(response.getHeaders());
                    return response;
                })
                .build();
    }

    /** Turns every OpenDota failure into an {@link OpenDotaException}, so data services need no try/catch. */
    public static RestClient.Builder openDotaClientBuilder(String apiUrl) {
        return RestClient.builder()
                .baseUrl(apiUrl)
                .requestInterceptor((request, body, execution) -> {
                    try {
                        return execution.execute(request, body);
                    } catch (IOException exception) {
                        throw new OpenDotaException("OpenDota could not be reached: "
                                + request.getMethod() + " " + request.getURI(), exception);
                    }
                })
                .requestInterceptor(new ProviderLoggingInterceptor("OpenDota"))
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    throw new OpenDotaException("OpenDota answered " + response.getStatusCode() + ": "
                            + request.getMethod() + " " + request.getURI(), response.getStatusCode());
                });
    }

}
