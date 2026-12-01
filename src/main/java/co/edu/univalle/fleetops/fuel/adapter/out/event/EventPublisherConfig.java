package co.edu.univalle.fleetops.fuel.adapter.out.event;

import co.edu.univalle.fleetops.fuel.application.port.out.EventPublisherPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;

/**
 * Chooses the event publisher: SNS when FUEL_EVENTS_TOPIC_ARN has a value (EC2), the log otherwise (local and
 * CI, where there is no AWS account). The core only sees {@link EventPublisherPort}.
 */
@Configuration
public class EventPublisherConfig {

    @Bean
    EventPublisherPort eventPublisherPort(@Value("${fuel.events.topic-arn:}") String topicArn) {
        if (topicArn.isBlank()) {
            return new LoggingEventPublisherAdapter();
        }
        SnsClient snsClient = SnsClient.builder()
                .region(Region.of(SnsEventPublisherAdapter.regionOf(topicArn)))
                .build();
        return new SnsEventPublisherAdapter(snsClient, topicArn);
    }
}
