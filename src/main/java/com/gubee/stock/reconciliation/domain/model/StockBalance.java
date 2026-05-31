package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record StockBalance(String accountId, String sku, int available, Instant updatedAt) {
	public StockBalance {
		if (available < 0) {
			throw new IllegalArgumentException("Stock balance cannot be negative");
		}
	}

	public StockBalance withAvailable(int newAvailable, Instant newUpdatedAt) {
		return new StockBalance(accountId, sku, newAvailable, newUpdatedAt);
	}
}
