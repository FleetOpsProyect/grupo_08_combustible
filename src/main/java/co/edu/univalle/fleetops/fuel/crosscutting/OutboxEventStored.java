package co.edu.univalle.fleetops.fuel.crosscutting;

import java.util.UUID;

/**
 * Spring application event: an event was stored in the outbox. The relay listens to it after the commit,
 * so the event reaches SNS right away instead of waiting for the next periodic run.
 *
 * @param eventId id of the stored event
 */
public record OutboxEventStored(UUID eventId) {
}
