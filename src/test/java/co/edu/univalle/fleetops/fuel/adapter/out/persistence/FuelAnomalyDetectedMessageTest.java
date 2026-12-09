package co.edu.univalle.fleetops.fuel.adapter.out.persistence;

import static co.edu.univalle.fleetops.fuel.FuelTestData.ASSIGNMENT_ID;
import static co.edu.univalle.fleetops.fuel.FuelTestData.DRIVER_ID;
import static co.edu.univalle.fleetops.fuel.FuelTestData.FUEL_RECORD_ID;
import static co.edu.univalle.fleetops.fuel.FuelTestData.NOW;
import static co.edu.univalle.fleetops.fuel.FuelTestData.ROUTE_ID;
import static co.edu.univalle.fleetops.fuel.FuelTestData.VEHICLE_ID;
import static co.edu.univalle.fleetops.fuel.FuelTestData.decimal;
import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.fleetops.fuel.domain.FuelAnomalyDetected;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FuelAnomalyDetectedMessageTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void should_write_display_fields_in_snake_case_and_preserve_ids() {
        JsonNode data = payload("ABC123", "Sample Driver");

        assertThat(data.path("vehicle_plate").asText()).isEqualTo("ABC123");
        assertThat(data.path("driver_name").asText()).isEqualTo("Sample Driver");
        assertThat(data.path("vehicle_id").asText()).isEqualTo(VEHICLE_ID);
        assertThat(data.path("driver_id").asText()).isEqualTo(DRIVER_ID.toString());
    }

    @Test
    void should_serialize_missing_display_fields_as_null() {
        JsonNode data = payload(null, null);

        assertThat(data.path("vehicle_plate").isNull()).isTrue();
        assertThat(data.path("driver_name").isNull()).isTrue();
    }

    private JsonNode payload(String vehiclePlate, String driverName) {
        FuelAnomalyDetected event = new FuelAnomalyDetected(FUEL_RECORD_ID, ASSIGNMENT_ID, VEHICLE_ID, DRIVER_ID,
                ROUTE_ID, vehiclePlate, driverName, decimal("8.00"), decimal("20.00"), decimal("12.000"),
                decimal("180000.00"), NOW);
        return mapper.valueToTree(FuelAnomalyDetectedMessage.of(UUID.randomUUID(), NOW, "corr-test", event))
                .path("data");
    }
}
