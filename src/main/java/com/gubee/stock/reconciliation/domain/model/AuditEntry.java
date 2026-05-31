package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record AuditEntry(
		String eventId,
		EventType type,
		EventStatus status,
		Instant occurredAt,
		Instant recordedAt,
		String accountId,
		String sku,
		String marketplace,
		String externalOrderId,
		Integer delta,
		Integer balanceAfter,
		String message
) {
	public static AuditEntry from(StockEvent event, EventStatus status, Instant recordedAt, Integer delta, Integer balanceAfter, String message) {
		return new AuditEntry(
				event.eventId(),
				event.type(),
				status,
				event.occurredAt(),
				recordedAt,
				event.accountId(),
				event.sku(),
				event.marketplace(),
				event.externalOrderId(),
				delta,
				balanceAfter,
				message
		);
	}
}
