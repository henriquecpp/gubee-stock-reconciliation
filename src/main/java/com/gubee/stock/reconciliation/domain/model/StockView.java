package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record StockView(String accountId, String sku, int available, Instant updatedAt) {
	public static StockView from(StockBalance balance) {
		return new StockView(balance.accountId(), balance.sku(), balance.available(), balance.updatedAt());
	}
}
