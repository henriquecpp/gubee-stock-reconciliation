package com.gubee.stock.reconciliation.domain.model;

import java.time.Instant;

public record EventProcessedNotification(
		String eventId,
		EventType type,
		EventStatus status,
		String accountId,
		String sku,
		Integer currentStock,
		Instant notifiedAt,
		String message
) {
	public static EventProcessedNotification from(EventProcessingResult result, Instant notifiedAt) {
		return new EventProcessedNotification(
				result.eventId(),
				result.type(),
				result.status(),
				result.accountId(),
				result.sku(),
				result.currentStock(),
				notifiedAt,
				result.message()
		);
	}
}
