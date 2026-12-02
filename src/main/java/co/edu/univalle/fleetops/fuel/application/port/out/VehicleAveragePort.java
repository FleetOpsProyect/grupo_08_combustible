package co.edu.univalle.fleetops.fuel.application.port.out;

import co.edu.univalle.fleetops.fuel.domain.VehicleFuelAverage;
import java.util.Optional;

/** Outbound port: average efficiency per vehicle, stored in its own table. */
public interface VehicleAveragePort {

    Optional<VehicleFuelAverage> findByVehicleId(String vehicleId);

    VehicleFuelAverage save(VehicleFuelAverage average);
}
