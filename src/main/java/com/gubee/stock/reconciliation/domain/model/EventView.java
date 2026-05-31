package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record EventView(
		String eventId,
		EventType type,
		EventStatus status,
		Instant occurredAt,
		Instant receivedAt,
		String accountId,
		String sku,
		String marketplace,
		String externalOrderId,
		String message
) {
	public static EventView from(StoredEvent event) {
		return new EventView(
				event.eventId(),
				event.type(),
				event.status(),
				event.occurredAt(),
				event.receivedAt(),
				event.accountId(),
				event.sku(),
				event.marketplace(),
				event.externalOrderId(),
				event.message()
		);
	}
}
