package com.omar.hotel_reservation.domain.service;

import com.omar.hotel_reservation.persistence.entity.OutboxEvent;
import com.omar.hotel_reservation.persistence.repository.OutboxEventRepository;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Log4j2
public class OutboxService {

    private static final String TRACE_PARENT = "traceparent";

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final Tracer tracer;
    private final Propagator propagator;
    private final OutboxMetrics metrics;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String topic, Long reservationId, Object payload) {
        repository.save(OutboxEvent.builder()
                .eventId(UUID.randomUUID())
                .topic(topic)
                .eventKey(reservationId.toString())
                .payload(jsonMapper.writeValueAsString(payload))
                .createdAt(LocalDateTime.now())
                .traceParent(currentTraceParent())
                .build());
    }

    @Scheduled(initialDelayString = "${hotel-reservation.outbox.interval}", fixedDelayString = "${hotel-reservation.outbox.interval}")
    @Transactional
    public void dispatch() {
        for (OutboxEvent event : repository.findTop100ByOrderById()) {
            try {
                send(event);
            } catch (RuntimeException exception) {
                log.warn("WARNING - Event {} not sent to {}, it will be sent again", event.getEventId(), event.getTopic(), exception);
                return;
            }
            repository.delete(event);
            metrics.countSent(event.getTopic());
        }
    }

    private void send(OutboxEvent event){
        Map<String, String> carrier = event.getTraceParent() == null ? Map.of() : Map.of(TRACE_PARENT, event.getTraceParent());
        Span span = propagator.extract(carrier, Map::get).name("outbox send").start();
        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            kafkaTemplate.send(toRecord(event)).join();
        } catch (RuntimeException exception) {
            span.error(exception);
            throw exception;
        } finally {
            span.end();
        }
    }

    private String currentTraceParent(){
        TraceContext context = tracer.currentTraceContext().context();
        if (context == null) {
            return null;
        }
        Map<String, String> carrier = new HashMap<>();
        propagator.inject(context, carrier, Map::put);
        return carrier.get(TRACE_PARENT);
    }

    private ProducerRecord<String, String> toRecord(OutboxEvent event){
        ProducerRecord<String, String> producerRecord = new ProducerRecord<>(event.getTopic(), event.getEventKey(), event.getPayload());
        producerRecord.headers().add("eventId", event.getEventId().toString().getBytes(StandardCharsets.UTF_8));
        return producerRecord;
    }
}
