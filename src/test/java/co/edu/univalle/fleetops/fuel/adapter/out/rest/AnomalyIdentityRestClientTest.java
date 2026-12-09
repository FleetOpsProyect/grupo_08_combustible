package co.edu.univalle.fleetops.fuel.adapter.out.rest;

import static co.edu.univalle.fleetops.fuel.FuelTestData.DRIVER_ID;
import static co.edu.univalle.fleetops.fuel.FuelTestData.VEHICLE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import co.edu.univalle.fleetops.fuel.domain.AnomalyIdentity;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AnomalyIdentityRestClientTest {

    private static final String VEHICLES_URL = "http://vehicles.test";
    private static final String DRIVERS_URL = "http://drivers.test";

    private MockRestServiceServer vehicleServer;
    private MockRestServiceServer driverServer;
    private AnomalyIdentityRestClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder vehicleBuilder = RestClient.builder().baseUrl(VEHICLES_URL);
        RestClient.Builder driverBuilder = RestClient.builder().baseUrl(DRIVERS_URL);
        vehicleServer = MockRestServiceServer.bindTo(vehicleBuilder).build();
        driverServer = MockRestServiceServer.bindTo(driverBuilder).build();
        client = new AnomalyIdentityRestClient(
                lookup(vehicleBuilder.build(), "/vehicles/{id}", "plate"),
                lookup(driverBuilder.build(), "/drivers/{id}", "full_name"));
    }

    @Test
    void should_read_display_values_from_both_providers() {
        vehicleServer.expect(requestTo(VEHICLES_URL + "/vehicles/" + VEHICLE_ID))
                .andRespond(withSuccess("{\"plate\":\"ABC123\"}", MediaType.APPLICATION_JSON));
        driverServer.expect(requestTo(DRIVERS_URL + "/drivers/" + DRIVER_ID))
                .andRespond(withSuccess("{\"full_name\":\"Sample Driver\"}", MediaType.APPLICATION_JSON));

        assertThat(client.find(VEHICLE_ID, DRIVER_ID)).isEqualTo(new AnomalyIdentity("ABC123", "Sample Driver"));
        vehicleServer.verify();
        driverServer.verify();
    }

    @Test
    void should_keep_the_driver_name_when_the_vehicle_provider_fails() {
        vehicleServer.expect(requestTo(VEHICLES_URL + "/vehicles/" + VEHICLE_ID)).andRespond(withServerError());
        driverServer.expect(requestTo(DRIVERS_URL + "/drivers/" + DRIVER_ID))
                .andRespond(withSuccess("{\"full_name\":\"Sample Driver\"}", MediaType.APPLICATION_JSON));

        assertThat(client.find(VEHICLE_ID, DRIVER_ID)).isEqualTo(new AnomalyIdentity(null, "Sample Driver"));
        vehicleServer.verify();
        driverServer.verify();
    }

    @Test
    void should_leave_fields_null_when_disabled_or_not_found() {
        AnomalyIdentityRestClient partiallyConfigured = new AnomalyIdentityRestClient(
                lookup(null, "/vehicles/{id}", "plate"),
                lookup(driverClient(), "/drivers/{id}", "full_name"));
        driverServer.expect(requestTo(DRIVERS_URL + "/drivers/" + DRIVER_ID)).andRespond(withResourceNotFound());

        assertThat(partiallyConfigured.find(VEHICLE_ID, DRIVER_ID)).isEqualTo(new AnomalyIdentity(null, null));
        driverServer.verify();
    }

    private RestClient driverClient() {
        RestClient.Builder builder = RestClient.builder().baseUrl(DRIVERS_URL);
        driverServer = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    private static AnomalyIdentityRestClient.Lookup lookup(RestClient restClient, String path, String field) {
        return new AnomalyIdentityRestClient.Lookup(restClient, CircuitBreaker.ofDefaults(field), path, field);
    }
}
