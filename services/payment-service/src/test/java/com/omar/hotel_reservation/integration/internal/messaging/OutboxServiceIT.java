package com.omar.hotel_reservation.integration.internal.messaging;

import com.omar.hotel_reservation.domain.service.OutboxMetrics;
import com.omar.hotel_reservation.domain.service.OutboxService;
import com.omar.hotel_reservation.persistence.repository.OutboxEventRepository;
import com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
@TestPropertySource(properties = "hotel-reservation.outbox.interval=1d")
class OutboxServiceIT extends AbstractIntegrationTest {

    private static final String TOPIC = "outbox-test-topic";

    @Autowired
    private OutboxService outboxService;

    @Autowired
    private OutboxEventRepository repository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private Tracer tracer;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private OutboxMetrics metrics;

    @MockitoSpyBean
    @SuppressWarnings("rawtypes")
    private KafkaTemplate kafkaTemplate;

    @BeforeEach
    void setup(){
        repository.deleteAllInBatch();
    }

    @Test
    @DisplayName("enqueue saves the event only when the transaction is committed")
    void enqueue_SavesEvent_WhenTransactionIsCommitted() {
        transactionTemplate.executeWithoutResult(status -> {
            enqueue(1L);
            status.setRollbackOnly();
        });
        assertThat(repository.count()).isZero();

        transactionTemplate.executeWithoutResult(status -> enqueue(1L));
        assertThat(repository.count()).isEqualTo(1);
        assertThatExceptionOfType(IllegalTransactionStateException.class).isThrownBy(() -> enqueue(1L));
    }

    @Test
    @DisplayName("dispatch keeps the events and their order when Kafka is unavailable")
    void dispatch_KeepsOrder_WhenKafkaIsUnavailable() {
        transactionTemplate.executeWithoutResult(status -> {
            enqueue(1L);
            enqueue(2L);
        });
        doThrow(new KafkaException("Kafka is unavailable")).doCallRealMethod()
                .when(kafkaTemplate).send(hasKey("1"));

        outboxService.dispatch();
        assertThat(repository.count()).isEqualTo(2);
        verify(kafkaTemplate, never()).send(hasKey("2"));

        outboxService.dispatch();
        assertThat(repository.count()).isZero();
        InOrder order = inOrder(kafkaTemplate);
        order.verify(kafkaTemplate, times(2)).send(hasKey("1"));
        order.verify(kafkaTemplate).send(hasKey("2"));
    }

    @Test
    @DisplayName("dispatch continues the trace of the request that caused the event")
    void dispatch_ContinuesTrace_WhenEventWasSavedDuringRequest() {
        Span request = tracer.nextSpan().start();
        try (Tracer.SpanInScope ignored = tracer.withSpan(request)) {
            transactionTemplate.executeWithoutResult(status -> enqueue(1L));
        } finally {
            request.end();
        }
        outboxService.dispatch();

        assertThat(repository.count()).isZero();
        ArgumentCaptor<ProducerRecord<String, String>> message = ArgumentCaptor.captor();
        verify(kafkaTemplate).send(message.capture());
        assertThat(new String(message.getValue().headers().lastHeader("traceparent").value())).contains(request.context().traceId());
        assertThat(tracer.currentSpan()).isNull();
    }

    @Test
    @DisplayName("metrics exist before the first event and count the events sent and pending")
    void dispatch_CountsEvents_WhenEventsAreSent() {
        assertThat(meterRegistry.find("outbox.sent").tag("topic", "payment-confirmation-topic").counter()).isNotNull();
        double sent = countSent();

        transactionTemplate.executeWithoutResult(status -> enqueue(1L));
        metrics.refreshPending();
        assertThat(meterRegistry.get("outbox.pending").gauge().value()).isEqualTo(1);

        outboxService.dispatch();
        metrics.refreshPending();
        assertThat(meterRegistry.get("outbox.pending").gauge().value()).isZero();
        assertThat(countSent()).isEqualTo(sent + 1);
    }

    private double countSent(){
        Counter counter = meterRegistry.find("outbox.sent").tag("topic", TOPIC).counter();
        return counter == null ? 0 : counter.count();
    }

    private ProducerRecord<String, String> hasKey(String key){
        return argThat(producerRecord -> producerRecord != null && key.equals(producerRecord.key()));
    }

    private void enqueue(Long reservationId){
        outboxService.enqueue(TOPIC, reservationId, Map.of("reservationId", reservationId));
    }
}
