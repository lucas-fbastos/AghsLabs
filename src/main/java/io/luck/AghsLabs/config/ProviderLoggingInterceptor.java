package io.luck.AghsLabs.config;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.util.logging.Logger;

/** Logs one line for each request to a data provider and one for its response. */
public class ProviderLoggingInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger LOGGER = Logger.getLogger(ProviderLoggingInterceptor.class.getName());

    private final String provider;

    public ProviderLoggingInterceptor(String provider) {
        this.provider = provider;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        // Without the query, which can hold search terms or an API key. Repeated in the response
        // line, because calls can run at the same time.
        String call = request.getMethod() + " " + request.getURI().getPath();
        LOGGER.info(provider + " request: " + call);
        try {
            ClientHttpResponse response = execution.execute(request, body);
            LOGGER.info(provider + " response: " + call + " " + response.getStatusCode().value());
            return response;
        } catch (IOException exception) {
            LOGGER.warning(provider + " response: " + call + " no response");
            throw exception;
        }
    }
}
