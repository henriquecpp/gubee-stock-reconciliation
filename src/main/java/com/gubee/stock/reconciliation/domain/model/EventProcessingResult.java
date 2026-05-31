package com.gubee.stock.reconciliation.domain.model;

public record EventProcessingResult(
		String eventId,
		EventType type,
		EventStatus status,
		String accountId,
		String sku,
		Integer currentStock,
		String message
) {
	public static EventProcessingResult of(StockEvent event, EventStatus status, Integer currentStock, String message) {
		return new EventProcessingResult(event.eventId(), event.type(), status, event.accountId(), event.sku(), currentStock, message);
	}
}
