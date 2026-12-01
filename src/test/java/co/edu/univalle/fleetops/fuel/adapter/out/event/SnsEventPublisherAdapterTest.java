package co.edu.univalle.fleetops.fuel.adapter.out.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.fleetops.fuel.application.exception.EventPublicationException;
import co.edu.univalle.fleetops.fuel.application.port.out.EventPublisherPort;
import co.edu.univalle.fleetops.fuel.application.port.out.OutboxMessage;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

/** SNS publisher and the choice between SNS and the log. */
class SnsEventPublisherAdapterTest {

    private static final String TOPIC_ARN = "arn:aws:sns:us-east-2:123456789012:fleetops_fuel_events";

    private final SnsClient snsClient = mock(SnsClient.class);
    private final SnsEventPublisherAdapter adapter = new SnsEventPublisherAdapter(snsClient, TOPIC_ARN);

    @Test
    void should_publish_payload_with_event_type_attribute() {
        // Given
        OutboxMessage message = new OutboxMessage(UUID.randomUUID(), "fuel_record_registered_event",
                "{\"event_type\":\"fuel_record_registered_event\"}");

        // When
        adapter.publish(message);

        // Then
        ArgumentCaptor<PublishRequest> request = ArgumentCaptor.forClass(PublishRequest.class);
        verify(snsClient).publish(request.capture());
        assertThat(request.getValue().topicArn()).isEqualTo(TOPIC_ARN);
        assertThat(request.getValue().message()).isEqualTo(message.payload());
        assertThat(request.getValue().messageAttributes().get("event_type").dataType()).isEqualTo("String");
        assertThat(request.getValue().messageAttributes().get("event_type").stringValue())
                .isEqualTo("fuel_record_registered_event");
    }

    @Test
    void should_fail_with_publication_exception_when_sns_is_not_reachable() {
        // Given
        when(snsClient.publish(any(PublishRequest.class)))
                .thenThrow(SdkClientException.create("Unable to execute HTTP request"));
        OutboxMessage message = new OutboxMessage(UUID.randomUUID(), "fuel_anomaly_detected_event", "{}");

        // When / Then
        assertThatThrownBy(() -> adapter.publish(message))
                .isInstanceOf(EventPublicationException.class)
                .hasMessageContaining("fuel_anomaly_detected_event");
    }

    @Test
    void should_close_the_sns_client() {
        adapter.close();

        verify(snsClient).close();
    }

    @Test
    void should_read_region_from_topic_arn() {
        assertThat(SnsEventPublisherAdapter.regionOf(TOPIC_ARN)).isEqualTo("us-east-2");
    }

    @Test
    void should_reject_value_that_is_not_an_sns_topic_arn() {
        assertThatThrownBy(() -> SnsEventPublisherAdapter.regionOf("fleetops_fuel_events"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnsEventPublisherAdapter.regionOf("arn:aws:sqs:us-east-2:123456789012:queue"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnsEventPublisherAdapter.regionOf("arn:aws:sns::123456789012:fleetops_fuel_events"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void should_use_log_publisher_when_topic_arn_is_empty() {
        EventPublisherPort publisher = new EventPublisherConfig().eventPublisherPort("");

        assertThat(publisher).isInstanceOf(LoggingEventPublisherAdapter.class);
    }

    @Test
    void should_use_sns_publisher_when_topic_arn_is_set() {
        EventPublisherPort publisher = new EventPublisherConfig().eventPublisherPort(TOPIC_ARN);

        assertThat(publisher).isInstanceOf(SnsEventPublisherAdapter.class);
        ((SnsEventPublisherAdapter) publisher).close();
    }
}
