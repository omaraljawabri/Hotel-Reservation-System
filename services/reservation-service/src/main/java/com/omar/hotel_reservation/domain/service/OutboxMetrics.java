package com.omar.hotel_reservation.domain.service;

import com.omar.hotel_reservation.persistence.repository.OutboxEventRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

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
        topics.forEach(topic -> sent(topic.name()));
    }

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
