package com.bankati.issuer.clearing;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

/** File de messages de la banque (contracts/EVENEMENTS.md). Durable : elle survit à un redémarrage de RabbitMQ. */
@Configuration
public class MessagingConfig {

    static final String QUEUE = "issuer.clearing-files";
    private static final String EXCHANGE = "cartati.events";
    private static final String ROUTING_KEY = "clearing.file.ready";

    @Bean
    TopicExchange events() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue clearingFiles() {
        return QueueBuilder.durable(QUEUE).build();
    }

    @Bean
    Binding clearingFilesBinding(Queue clearingFiles, TopicExchange events) {
        return BindingBuilder.bind(clearingFiles).to(events).with(ROUTING_KEY);
    }

    @Bean
    MessageConverter jsonMessages(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }
}
