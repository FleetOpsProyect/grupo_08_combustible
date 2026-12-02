package co.edu.univalle.fleetops.fuel.adapter.out.rest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.UUID;

/**
 * Fields of GET /assignment/{assignment_id} (Assignments, G2) that Fuel reads. The rest of the response is
 * ignored. G2 sends vehicle_id as free text (for example "veh-1"), so it is not parsed as a UUID.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
record AssignmentResponse(String status, String vehicleId, UUID driverId) {
}
