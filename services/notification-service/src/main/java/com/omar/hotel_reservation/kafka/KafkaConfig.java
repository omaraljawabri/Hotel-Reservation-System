package com.omar.hotel_reservation.kafka;

import com.omar.hotel_reservation.exceptions.EmailRejectedException;
import jakarta.mail.MessagingException;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJacksonJsonMessageConverter;
import org.springframework.util.backoff.ExponentialBackOff;
import org.thymeleaf.exceptions.TemplateEngineException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic confirmReservationTopic(){
        return TopicBuilder
                .name("confirm-reservation-topic")
                .build();
    }

    @Bean
    public NewTopic cancelReservationTopic(){
        return TopicBuilder
                .name("cancel-reservation-topic")
                .build();
    }

    @Bean
    public NewTopic expireReservationTopic(){
        return TopicBuilder
                .name("expire-reservation-topic")
                .build();
    }

    @Bean
    public NewTopic paymentConfirmationTopic(){
        return TopicBuilder
                .name("payment-confirmation-topic")
                .build();
    }

    @Bean
    public NewTopic paymentRefundTopic(){
        return TopicBuilder
                .name("payment-refund-topic")
                .build();
    }

    // The JSON is read as the type of the listener's parameter
    @Bean
    public RecordMessageConverter messageConverter(JsonMapper jsonMapper){
        return new StringJacksonJsonMessageConverter(jsonMapper);
    }

    // Waits longer after each failure and only gives up after an hour, sending the message to the "-dlt" topic.
    // A message that can't be read or an email that will never be accepted goes there right away
    @Bean
    public DefaultErrorHandler errorHandler(KafkaOperations<?, ?> kafkaOperations){
        ExponentialBackOff backOff = new ExponentialBackOff(Duration.ofSeconds(1).toMillis(), 2);
        backOff.setMaxInterval(Duration.ofSeconds(30).toMillis());
        backOff.setMaxElapsedTime(Duration.ofHours(1).toMillis());
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafkaOperations), backOff);
        errorHandler.addNotRetryableExceptions(EmailRejectedException.class, MessagingException.class, TemplateEngineException.class);
        return errorHandler;
    }
}
