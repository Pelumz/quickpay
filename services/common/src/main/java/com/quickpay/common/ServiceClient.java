package com.quickpay.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Service-to-service HTTP (the Feign proxies in WayaQuick). Always sends the internal token. */
@Component
public class ServiceClient {
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final Services services;
    private final RestClient client;
    private final String internalToken;

    public ServiceClient(Services services, @Value("${QP_INTERNAL_TOKEN:quickpay-local-internal-token}") String internalToken) {
        this.services = services;
        this.internalToken = internalToken;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
        JdkClientHttpRequestFactory f = new JdkClientHttpRequestFactory(http);
        f.setReadTimeout(Duration.ofSeconds(120));
        this.client = RestClient.builder().requestFactory(f).build();
    }

    public Map<String, Object> get(String service, String path) {
        return client.get().uri(services.url(service) + path)
                .header(AuthFilter.INTERNAL_HEADER, internalToken)
                .retrieve().body(MAP);
    }

    public List<Map<String, Object>> getList(String service, String path) {
        return client.get().uri(services.url(service) + path)
                .header(AuthFilter.INTERNAL_HEADER, internalToken)
                .retrieve().body(LIST);
    }

    public Map<String, Object> post(String service, String path, Object body) {
        return client.post().uri(services.url(service) + path)
                .header(AuthFilter.INTERNAL_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body == null ? Map.of() : body)
                .retrieve().body(MAP);
    }

    public void postRaw(String url, Object body) {
        client.post().uri(url)
                .header(AuthFilter.INTERNAL_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().toBodilessEntity();
    }

    public static String errorMessage(RestClientResponseException ex) {
        try {
            Map<?, ?> m = MAPPER.readValue(ex.getResponseBodyAsString(), Map.class);
            Object e = m.get("error");
            if (e != null) return e.toString();
        } catch (Exception ignored) {
        }
        return "Downstream error " + ex.getStatusCode().value();
    }
}
