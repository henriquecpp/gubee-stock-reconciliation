package com.gubee.stock.reconciliation.domain.model;

public enum EventType {
	ORDER_CREATED,
	ORDER_CANCELLED,
	STOCK_ADJUSTED,
	STOCK_SYNC_SENT,
	MARKETPLACE_STOCK_RESTORED;

	public boolean isOrderReversal() {
		return this == ORDER_CANCELLED || this == MARKETPLACE_STOCK_RESTORED;
	}
}
