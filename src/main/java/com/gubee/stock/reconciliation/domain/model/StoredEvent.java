package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record StoredEvent(
		String eventId,
		EventType type,
		EventStatus status,
		Instant occurredAt,
		Instant receivedAt,
		String marketplace,
		String accountId,
		String externalOrderId,
		String sku,
		Integer quantity,
		Integer available,
		String reason,
		Integer quantitySent,
		String logicalKey,
		String message
) {
	public static StoredEvent from(StockEvent event, EventStatus status, Instant receivedAt, String logicalKey, String message) {
		return new StoredEvent(
				event.eventId(),
				event.type(),
				status,
				event.occurredAt(),
				receivedAt,
				event.marketplace(),
				event.accountId(),
				event.externalOrderId(),
				event.sku(),
				event.quantity(),
				event.available(),
				event.reason(),
				event.quantitySent(),
				logicalKey,
				message
		);
	}

	public StockEvent toStockEvent() {
		return new StockEvent(
				eventId,
				type,
				occurredAt,
				marketplace,
				accountId,
				externalOrderId,
				sku,
				quantity,
				available,
				reason,
				quantitySent
		);
	}

	public StoredEvent withStatus(EventStatus newStatus, String newMessage) {
		return new StoredEvent(
				eventId,
				type,
				newStatus,
				occurredAt,
				receivedAt,
				marketplace,
				accountId,
				externalOrderId,
				sku,
				quantity,
				available,
				reason,
				quantitySent,
				logicalKey,
				newMessage
		);
	}
}
