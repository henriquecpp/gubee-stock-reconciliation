package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record StockEvent(
		String eventId,
		EventType type,
		Instant occurredAt,
		String marketplace,
		String accountId,
		String externalOrderId,
		String sku,
		Integer quantity,
		Integer available,
		String reason,
		Integer quantitySent
) {
	public int requiredQuantity() {
		if (quantity == null) {
			throw new IllegalStateException("Quantity is required for " + type);
		}
		return quantity;
	}

	public int requiredAvailable() {
		if (available == null) {
			throw new IllegalStateException("Available is required for " + type);
		}
		return available;
	}
}
