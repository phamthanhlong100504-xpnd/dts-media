package com.dts.media.infrastructure.configuration;

import com.dts.media.application.dto.UploadVerificationMessage;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.Map;

@EnableKafka
@Configuration
public class KafkaConsumerConfiguration {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Value("${spring.kafka.consumer.group-id:media-upload-worker}")
    private String groupId;

    @Bean
    public ConsumerFactory<String, UploadVerificationMessage> consumerFactory() {
        JsonDeserializer<UploadVerificationMessage> deserializer = new JsonDeserializer<>(UploadVerificationMessage.class, false);
        deserializer.addTrustedPackages("com.dts.media");

        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        return new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), deserializer);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, UploadVerificationMessage> kafkaListenerContainerFactory(
            ConsumerFactory<String, UploadVerificationMessage> consumerFactory,
            ObjectProvider<KafkaTemplate<String, UploadVerificationMessage>> kafkaTemplateProvider) {
        ConcurrentKafkaListenerContainerFactory<String, UploadVerificationMessage> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);

        KafkaTemplate<String, UploadVerificationMessage> template = kafkaTemplateProvider.getIfAvailable();
        DefaultErrorHandler errorHandler = template != null
                ? new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), new FixedBackOff(5000L, 3L))
                : new DefaultErrorHandler(new FixedBackOff(5000L, 3L));
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);
        factory.setCommonErrorHandler(errorHandler);
        return factory;
    }
}
