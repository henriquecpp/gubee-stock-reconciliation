package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.domain.model.EventProcessingResult;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;

public record EventResponse(
		String eventId,
		EventType type,
		EventStatus status,
		String accountId,
		String sku,
		Integer currentStock,
		String message
) {
	static EventResponse from(EventProcessingResult result) {
		return new EventResponse(
				result.eventId(),
				result.type(),
				result.status(),
				result.accountId(),
				result.sku(),
				result.currentStock(),
				result.message()
		);
	}
}
