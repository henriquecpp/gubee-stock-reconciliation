package com.gubee.stock.reconciliation.adapter.out.kafka;

import com.gubee.stock.reconciliation.application.port.out.StockEventNotificationPort;
import com.gubee.stock.reconciliation.domain.model.EventProcessedNotification;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnMissingBean(StockEventNotificationPort.class)
class NoopStockEventNotificationAdapter implements StockEventNotificationPort {
	@Override
	public void publish(EventProcessedNotification notification) {
	}
}
