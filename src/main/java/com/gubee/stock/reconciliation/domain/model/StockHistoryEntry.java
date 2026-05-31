package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record StockHistoryEntry(
		String eventId,
		EventType type,
		EventStatus status,
		Instant occurredAt,
		Instant recordedAt,
		String marketplace,
		String externalOrderId,
		Integer delta,
		Integer balanceAfter,
		String message
) {
	public static StockHistoryEntry from(AuditEntry entry) {
		return new StockHistoryEntry(
				entry.eventId(),
				entry.type(),
				entry.status(),
				entry.occurredAt(),
				entry.recordedAt(),
				entry.marketplace(),
				entry.externalOrderId(),
				entry.delta(),
				entry.balanceAfter(),
				entry.message()
		);
	}
}
