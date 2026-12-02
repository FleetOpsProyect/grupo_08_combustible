-- Assignments (G2) and Telemetry and Routes (G6) send vehicle_id as free text (for example "veh-1"),
-- not as a UUID. Existing UUID values are kept as their text form.
ALTER TABLE fuel_records ALTER COLUMN vehicle_id TYPE VARCHAR(64) USING vehicle_id::text;
ALTER TABLE vehicle_fuel_averages ALTER COLUMN vehicle_id TYPE VARCHAR(64) USING vehicle_id::text;
