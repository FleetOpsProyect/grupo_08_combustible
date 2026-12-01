package co.edu.univalle.fleetops.fuel.adapter.in.scheduler;

import co.edu.univalle.fleetops.fuel.application.port.in.RelayOutboxUseCase;
import co.edu.univalle.fleetops.fuel.crosscutting.OutboxEventStored;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Inbound adapter that asks the core to publish the pending outbox events:
 * right after a transaction that stored an event commits, and every OUTBOX_RELAY_INTERVAL_MS as a fallback
 * for events that SNS did not receive. Both runs go through the single scheduler thread, so they never overlap.
 */
@Component
public class OutboxRelayScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final RelayOutboxUseCase relayOutbox;
    private final TaskScheduler taskScheduler;

    /**
     * Creates the scheduler.
     *
     * @param relayOutbox   inbound port of the relay
     * @param taskScheduler scheduler thread shared with the periodic run
     */
    public OutboxRelayScheduler(RelayOutboxUseCase relayOutbox, TaskScheduler taskScheduler) {
        this.relayOutbox = relayOutbox;
        this.taskScheduler = taskScheduler;
    }

    /**
     * Publishes as soon as the fuel record and its events are committed.
     *
     * @param event the event stored in the outbox
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOutboxEventStored(OutboxEventStored event) {
        taskScheduler.schedule(this::relay, Instant.now());
    }

    /**
     * Runs one relay cycle.
     *
     * @return number of events published in this cycle
     */
    @Scheduled(fixedDelayString = "${fuel.outbox.relay-interval-ms}")
    public int relay() {
        int published = relayOutbox.relayPending();
        if (published > 0) {
            LOG.info("Outbox relay published {} event(s)", published);
        }
        return published;
    }
}
