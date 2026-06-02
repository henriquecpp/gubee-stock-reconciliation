package com.gubee.stock.reconciliation.adapter.out.kafka;

import com.gubee.stock.reconciliation.application.port.out.StockEventNotificationPort;
import com.gubee.stock.reconciliation.domain.model.EventProcessedNotification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
class KafkaStockEventNotificationAdapter implements StockEventNotificationPort {
	private final KafkaTemplate<String, EventProcessedNotification> kafkaTemplate;
	private final String topic;

	KafkaStockEventNotificationAdapter(
			KafkaTemplate<String, EventProcessedNotification> kafkaTemplate,
			@Value("${app.kafka.stock-events-topic}") String topic
	) {
		this.kafkaTemplate = kafkaTemplate;
		this.topic = topic;
	}

	@Override
	public void publish(EventProcessedNotification notification) {
		kafkaTemplate.send(topic, notification.eventId(), notification);
	}
}
