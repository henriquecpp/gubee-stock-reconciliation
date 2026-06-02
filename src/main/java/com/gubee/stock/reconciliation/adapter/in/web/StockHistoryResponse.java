package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;
import com.gubee.stock.reconciliation.domain.model.StockHistoryEntry;

import java.time.Instant;

public record StockHistoryResponse(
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
	static StockHistoryResponse from(StockHistoryEntry entry) {
		return new StockHistoryResponse(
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
