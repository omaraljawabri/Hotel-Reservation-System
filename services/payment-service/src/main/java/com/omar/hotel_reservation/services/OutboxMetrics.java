package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.repositories.OutboxEventRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

// What happens to the reservations and payments is sent as events, so the topics also count the business
@Component
public class OutboxMetrics {

    private final MeterRegistry registry;
    private final OutboxEventRepository repository;
    private volatile double pending = Double.NaN;

    public OutboxMetrics(MeterRegistry registry, OutboxEventRepository repository, List<NewTopic> topics) {
        this.registry = registry;
        this.repository = repository;
        Gauge.builder("outbox.pending", () -> pending)
                .description("Events waiting to be sent to Kafka")
                .register(registry);
        // Prometheus only sees an increase when the counter already existed with zero
        topics.forEach(topic -> sent(topic.name()));
    }

    // Counted here and not when the metrics are read, which would hang all of them when the database is down
    @Scheduled(fixedDelayString = "${hotel-reservation.outbox.metrics-interval}")
    public void refreshPending(){
        try {
            pending = repository.count();
        } catch (RuntimeException exception) {
            pending = Double.NaN;
            throw exception;
        }
    }

    public void countSent(String topic){
        sent(topic).increment();
    }

    private Counter sent(String topic){
        return Counter.builder("outbox.sent").description("Events sent to Kafka").tag("topic", topic).register(registry);
    }
}
