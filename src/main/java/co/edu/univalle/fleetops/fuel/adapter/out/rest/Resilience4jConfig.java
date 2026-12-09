package co.edu.univalle.fleetops.fuel.adapter.out.rest;

import co.edu.univalle.fleetops.fuel.crosscutting.AuthorizationPropagationInterceptor;
import co.edu.univalle.fleetops.fuel.crosscutting.CorrelationIdPropagationInterceptor;
import co.edu.univalle.fleetops.fuel.utilities.AppConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Wires the outbound REST adapters: one RestClient per dependency with connect and read timeout
 * (2 s, from configuration), the X-Correlation-Id and Authorization propagation, and one Circuit Breaker
 * per dependency.
 */
@Configuration
public class Resilience4jConfig {

    @Bean
    AssignmentRestClient assignmentRestClient(RestClient.Builder builder, AppConfig config,
                                              CorrelationIdPropagationInterceptor correlationId,
                                              AuthorizationPropagationInterceptor authorization) {
        RestClient client = restClient(builder, config.assignments().baseUrl(), config, correlationId,
                authorization);
        return new AssignmentRestClient(client, circuitBreaker(AssignmentRestClient.DEPENDENCY, config),
                config.assignments().inProgressState());
    }

    @Bean
    RouteRestClient routeRestClient(RestClient.Builder builder, AppConfig config,
                                    CorrelationIdPropagationInterceptor correlationId,
                                    AuthorizationPropagationInterceptor authorization) {
        RestClient client = restClient(builder, config.routes().baseUrl(), config, correlationId, authorization);
        return new RouteRestClient(client, circuitBreaker(RouteRestClient.DEPENDENCY, config),
                config.routes().inProgressStatus());
    }

    @Bean
    AnomalyIdentityRestClient anomalyIdentityRestClient(RestClient.Builder builder, AppConfig config,
                                                        CorrelationIdPropagationInterceptor correlationId,
                                                        @Value("${fuel.vehicles.base-url}") String vehiclesBaseUrl,
                                                        @Value("${fuel.drivers.base-url}") String driversBaseUrl) {
        return new AnomalyIdentityRestClient(
                identityLookup(builder, config, correlationId, vehiclesBaseUrl,
                        "vehicles", "/vehicles/{id}", "plate"),
                identityLookup(builder, config, correlationId, driversBaseUrl,
                        "drivers", "/drivers/{id}", "full_name"));
    }

    private static AnomalyIdentityRestClient.Lookup identityLookup(RestClient.Builder builder, AppConfig config,
            CorrelationIdPropagationInterceptor correlationId, String baseUrl, String dependency,
            String path, String field) {
        RestClient client = baseUrl.isBlank() ? null : builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory(config))
                .requestInterceptor(correlationId)
                .build();
        return new AnomalyIdentityRestClient.Lookup(client, circuitBreaker(dependency, config), path, field);
    }

    static CircuitBreaker circuitBreaker(String name, AppConfig config) {
        AppConfig.CircuitBreakerSettings settings = config.circuitBreaker();
        CircuitBreakerConfig circuitConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(settings.failureRateThreshold())
                .slidingWindowSize(settings.slidingWindowSize())
                .minimumNumberOfCalls(settings.minimumCalls())
                .waitDurationInOpenState(Duration.ofMillis(settings.waitOpenMs()))
                .build();
        return CircuitBreaker.of(name, circuitConfig);
    }

    private static RestClient restClient(RestClient.Builder builder, String baseUrl, AppConfig config,
                                         CorrelationIdPropagationInterceptor correlationId,
                                         AuthorizationPropagationInterceptor authorization) {
        return builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory(config))
                .requestInterceptor(correlationId)
                .requestInterceptor(authorization)
                .build();
    }

    private static SimpleClientHttpRequestFactory requestFactory(AppConfig config) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofMillis(config.http().timeoutMs());
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return factory;
    }
}
