package co.edu.univalle.fleetops.fuel.application.port.out;

import co.edu.univalle.fleetops.fuel.domain.AnomalyIdentity;
import java.util.UUID;

/** Resolves optional notification details without blocking an alert on lookup failure. */
@FunctionalInterface
public interface AnomalyIdentityPort {

    AnomalyIdentity find(String vehicleId, UUID driverId);
}
