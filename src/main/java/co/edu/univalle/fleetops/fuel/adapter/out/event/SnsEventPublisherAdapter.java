package co.edu.univalle.fleetops.fuel.adapter.out.event;

import co.edu.univalle.fleetops.fuel.application.exception.EventPublicationException;
import co.edu.univalle.fleetops.fuel.application.port.out.EventPublisherPort;
import co.edu.univalle.fleetops.fuel.application.port.out.OutboxMessage;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;
import software.amazon.awssdk.services.sns.model.PublishRequest;

/**
 * Outbound adapter: publishes the outbox events to the SNS topic of the service (fleetops_fuel_events).
 * The message is the contract JSON as is, and the event name goes in the "event_type" message attribute,
 * so each consumer subscribes its SQS queue with a filter policy on it (shared convention of the groups).
 */
public class SnsEventPublisherAdapter implements EventPublisherPort, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(SnsEventPublisherAdapter.class);

    /** Message attribute that the subscribers filter on. */
    static final String EVENT_TYPE_ATTRIBUTE = "event_type";

    private final SnsClient snsClient;
    private final String topicArn;

    /**
     * Creates the adapter.
     *
     * @param snsClient SNS client of the topic region; credentials come from the EC2 instance role
     * @param topicArn  ARN of fleetops_fuel_events
     */
    public SnsEventPublisherAdapter(SnsClient snsClient, String topicArn) {
        this.snsClient = snsClient;
        this.topicArn = topicArn;
    }

    @Override
    public void publish(OutboxMessage message) {
        PublishRequest request = PublishRequest.builder()
                .topicArn(topicArn)
                .message(message.payload())
                .messageAttributes(Map.of(EVENT_TYPE_ATTRIBUTE, MessageAttributeValue.builder()
                        .dataType("String")
                        .stringValue(message.eventType())
                        .build()))
                .build();
        try {
            snsClient.publish(request);
        } catch (SdkException brokerError) {
            LOG.warn("SNS did not receive event_type={} event_id={}; it stays in the outbox and is retried: {}",
                    message.eventType(), message.eventId(), brokerError.getMessage());
            throw new EventPublicationException(
                    "SNS did not receive " + message.eventType() + " " + message.eventId(), brokerError);
        }
    }

    @Override
    public void close() {
        snsClient.close();
    }

    /**
     * Region of an SNS topic ARN (arn:aws:sns:region:account:name).
     *
     * @param topicArn topic ARN
     * @return the region
     */
    static String regionOf(String topicArn) {
        String[] parts = topicArn.split(":");
        if (parts.length != 6 || !topicArn.startsWith("arn:aws:sns:") || parts[3].isBlank()) {
            throw new IllegalArgumentException("FUEL_EVENTS_TOPIC_ARN is not an SNS topic ARN: " + topicArn);
        }
        return parts[3];
    }
}
