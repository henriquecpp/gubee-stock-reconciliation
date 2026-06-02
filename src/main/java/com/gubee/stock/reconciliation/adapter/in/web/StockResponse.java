package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.domain.model.StockView;

import java.time.Instant;

public record StockResponse(String accountId, String sku, int available, Instant updatedAt) {
	static StockResponse from(StockView stock) {
		return new StockResponse(stock.accountId(), stock.sku(), stock.available(), stock.updatedAt());
	}
}
