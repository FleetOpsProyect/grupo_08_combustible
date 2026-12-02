package co.edu.univalle.fleetops.fuel.adapter.out.rest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.UUID;

/**
 * Fields of the paginated GET /route (Telemetry and Routes, G6) that Fuel reads. G6 names the list
 * "contenido"; the rest of the page (page, size, total) and of each route is ignored.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record RoutePageResponse(List<Route> contenido) {

    /** One route of the page. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Route(UUID id) {
    }
}
