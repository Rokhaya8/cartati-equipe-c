package com.bankati.issuer.client;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.MDC;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.bankati.issuer.config.CorrelationIdFilter;

/**
 * Crée les clients HTTP du service. Chaque client a obligatoirement deux délais maximum,
 * et transmet l'identifiant de corrélation pour suivre un paiement d'un service à l'autre.
 */
@Component
public class HttpClients {

    private final RestClient.Builder builder;

    public HttpClients(RestClient.Builder builder) {
        this.builder = builder;
    }

    public RestClient create(String baseUrl, Duration connectTimeout, Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        return builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .requestInterceptor((request, body, execution) -> {
                    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                    if (correlationId != null) {
                        request.getHeaders().set(CorrelationIdFilter.HEADER, correlationId);
                    }
                    return execution.execute(request, body);
                })
                .build();
    }
}
