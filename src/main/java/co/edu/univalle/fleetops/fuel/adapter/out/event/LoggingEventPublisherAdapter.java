package co.edu.univalle.fleetops.fuel.adapter.out.event;

import co.edu.univalle.fleetops.fuel.application.port.out.EventPublisherPort;
import co.edu.univalle.fleetops.fuel.application.port.out.OutboxMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * [Archetype Convention Addition] Event publisher for local runs and CI, where there is no SNS topic:
 * writes the event to the log. {@link EventPublisherConfig} uses it when FUEL_EVENTS_TOPIC_ARN is empty.
 */
public class LoggingEventPublisherAdapter implements EventPublisherPort {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingEventPublisherAdapter.class);

    @Override
    public void publish(OutboxMessage message) {
        LOG.info("Event written to log (FUEL_EVENTS_TOPIC_ARN empty): event_type={} event_id={} payload={}",
                message.eventType(), message.eventId(), message.payload());
    }
}
