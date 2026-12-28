package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.entities.OutboxEvent;
import com.omar.hotel_reservation.repositories.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Log4j2
public class OutboxService {

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    // Saved with the change that caused the event: either both exist or neither does
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String topic, Long reservationId, Object payload) {
        repository.save(OutboxEvent.builder()
                .eventId(UUID.randomUUID())
                .topic(topic)
                .eventKey(reservationId.toString())
                .payload(jsonMapper.writeValueAsString(payload))
                .createdAt(LocalDateTime.now())
                .build());
    }

    // Stops at the first failure to keep the order. An event can be sent twice, so the consumers must accept repetition
    @Scheduled(fixedDelayString = "${hotel-reservation.outbox.interval}")
    @Transactional
    public void dispatch() {
        for (OutboxEvent event : repository.findTop100ByOrderById()) {
            try {
                kafkaTemplate.send(toRecord(event)).join();
            } catch (RuntimeException exception) {
                log.warn("WARNING - Event {} not sent to {}, it will be sent again", event.getEventId(), event.getTopic(), exception);
                return;
            }
            repository.delete(event);
        }
    }

    // The key keeps the events of a reservation in order
    private ProducerRecord<String, String> toRecord(OutboxEvent event){
        ProducerRecord<String, String> producerRecord = new ProducerRecord<>(event.getTopic(), event.getEventKey(), event.getPayload());
        producerRecord.headers().add("eventId", event.getEventId().toString().getBytes(StandardCharsets.UTF_8));
        return producerRecord;
    }
}
