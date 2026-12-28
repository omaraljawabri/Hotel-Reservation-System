package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.repositories.OutboxEventRepository;
import com.omar.hotel_reservation.services.OutboxService;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

    @MockitoSpyBean
    @SuppressWarnings("rawtypes")
    private KafkaTemplate kafkaTemplate;

    @BeforeEach
    void setup(){
        repository.deleteAll();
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

    private ProducerRecord<String, String> hasKey(String key){
        return argThat(producerRecord -> producerRecord != null && key.equals(producerRecord.key()));
    }

    private void enqueue(Long reservationId){
        outboxService.enqueue(TOPIC, reservationId, Map.of("reservationId", reservationId));
    }
}
