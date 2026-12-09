package co.edu.univalle.fleetops.fuel.domain;

/** Display details for an anomaly notification. Either value may be unavailable. */
public record AnomalyIdentity(String vehiclePlate, String driverName) {
}
