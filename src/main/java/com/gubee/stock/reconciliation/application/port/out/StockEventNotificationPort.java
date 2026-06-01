package com.gubee.stock.reconciliation.application.port.out;

import com.gubee.stock.reconciliation.domain.model.EventProcessedNotification;

public interface StockEventNotificationPort {
	void publish(EventProcessedNotification notification);
}
