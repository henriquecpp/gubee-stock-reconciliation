package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.domain.model.EventType;
import com.gubee.stock.reconciliation.domain.model.StockEvent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;

public record StockEventRequest(
		@NotBlank String eventId,
		@NotNull EventType type,
		@NotNull Instant occurredAt,
		String marketplace,
		@NotBlank String accountId,
		String externalOrderId,
		@NotBlank String sku,
		@Positive Integer quantity,
		@PositiveOrZero Integer available,
		String reason,
		@PositiveOrZero Integer quantitySent
) {
	public StockEvent toCommand() {
		validateBusinessFields();
		return new StockEvent(
				trim(eventId),
				type,
				occurredAt,
				trimToNull(marketplace),
				trim(accountId),
				trimToNull(externalOrderId),
				trim(sku),
				quantity,
				available,
				trimToNull(reason),
				quantitySent
		);
	}

	private void validateBusinessFields() {
		switch (type) {
			case ORDER_CREATED, ORDER_CANCELLED, MARKETPLACE_STOCK_RESTORED -> {
				requireText(marketplace, "marketplace is required for " + type);
				requireText(externalOrderId, "externalOrderId is required for " + type);
				requirePositive(quantity, "quantity is required and must be positive for " + type);
			}
			case STOCK_ADJUSTED -> requireZeroOrPositive(available, "available is required and cannot be negative for STOCK_ADJUSTED");
			case STOCK_SYNC_SENT -> {
				requireText(marketplace, "marketplace is required for STOCK_SYNC_SENT");
				requireZeroOrPositive(quantitySent, "quantitySent is required and cannot be negative for STOCK_SYNC_SENT");
			}
		}
	}

	private static void requireText(String value, String message) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(message);
		}
	}

	private static void requirePositive(Integer value, String message) {
		if (value == null || value <= 0) {
			throw new IllegalArgumentException(message);
		}
	}

	private static void requireZeroOrPositive(Integer value, String message) {
		if (value == null || value < 0) {
			throw new IllegalArgumentException(message);
		}
	}

	private static String trim(String value) {
		return value.trim();
	}

	private static String trimToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
