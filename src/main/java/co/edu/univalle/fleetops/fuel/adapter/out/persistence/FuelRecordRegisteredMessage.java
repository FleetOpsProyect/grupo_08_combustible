package co.edu.univalle.fleetops.fuel.adapter.out.persistence;

import co.edu.univalle.fleetops.fuel.domain.FuelRecord;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Contract of fuel_record_registered_event, the creation event of the CRUD events convention (26 Oct 2026):
 * published for every stored fuel record, anomalous or not. Same envelope as fuel_anomaly_detected_event.
 * Reports (G10) reads it to keep its fuel projection.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
record FuelRecordRegisteredMessage(
        UUID eventId,
        String eventType,
        OffsetDateTime occurredAt,
        String source,
        String correlationId,
        Data data) {

    static final String EVENT_TYPE = "fuel_record_registered_event";

    static FuelRecordRegisteredMessage of(UUID eventId, OffsetDateTime occurredAt, String correlationId,
                                          FuelRecord fuelRecord) {
        return new FuelRecordRegisteredMessage(eventId, EVENT_TYPE, occurredAt,
                FuelAnomalyDetectedMessage.SERVICE_SLUG, correlationId, new Data(
                fuelRecord.id(), fuelRecord.assignmentId(), fuelRecord.vehicleId(), fuelRecord.driverId(),
                fuelRecord.routeId(), fuelRecord.gallonsPurchased(), fuelRecord.totalCost(), fuelRecord.odometerKm(),
                fuelRecord.fullTank(), fuelRecord.efficiencyKmPerGallon(), fuelRecord.anomalousConsumption(),
                fuelRecord.recordedAt()));
    }

    /** Payload ("data") of the event. efficiency_km_per_gallon is null for a partial or first full tank. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Data(
            UUID fuelRecordId,
            UUID assignmentId,
            String vehicleId,
            UUID driverId,
            UUID routeId,
            BigDecimal gallonsPurchased,
            BigDecimal totalCost,
            BigDecimal odometerKm,
            boolean fullTank,
            BigDecimal efficiencyKmPerGallon,
            boolean anomalousConsumption,
            OffsetDateTime recordedAt) {
    }
}
