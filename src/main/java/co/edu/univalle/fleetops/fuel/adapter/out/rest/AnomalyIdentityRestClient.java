package co.edu.univalle.fleetops.fuel.adapter.out.rest;

import co.edu.univalle.fleetops.fuel.application.port.out.AnomalyIdentityPort;
import co.edu.univalle.fleetops.fuel.domain.AnomalyIdentity;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.UUID;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Best-effort lookups from Vehicles (G7) and Drivers (G9) for anomaly notifications. */
final class AnomalyIdentityRestClient implements AnomalyIdentityPort {

    private final Lookup vehicles;
    private final Lookup drivers;

    AnomalyIdentityRestClient(Lookup vehicles, Lookup drivers) {
        this.vehicles = vehicles;
        this.drivers = drivers;
    }

    @Override
    public AnomalyIdentity find(String vehicleId, UUID driverId) {
        return new AnomalyIdentity(vehicles.get(vehicleId), drivers.get(driverId));
    }

    record Lookup(RestClient client, CircuitBreaker circuitBreaker, String path, String field) {

        String get(Object id) {
            if (client == null) {
                return null;
            }
            try {
                return circuitBreaker.executeSupplier(() -> client.get().uri(path, id)
                        .exchange((request, response) -> {
                            if (response.getStatusCode().value() == 404) {
                                return null;
                            }
                            if (!response.getStatusCode().is2xxSuccessful()) {
                                throw new RestClientException("Display lookup returned " + response.getStatusCode());
                            }
                            JsonNode body = response.bodyTo(JsonNode.class);
                            return body == null ? null : body.path(field).textValue();
                        }));
            } catch (CallNotPermittedException | RestClientException ignored) {
                return null;
            }
        }
    }
}
