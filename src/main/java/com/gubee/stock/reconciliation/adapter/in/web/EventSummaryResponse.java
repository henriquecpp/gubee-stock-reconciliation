package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;
import com.gubee.stock.reconciliation.domain.model.EventView;

import java.time.Instant;

public record EventSummaryResponse(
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
	static EventSummaryResponse from(EventView event) {
		return new EventSummaryResponse(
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
