package com.gubee.stock.reconciliation.domain.model;

public class StockNotFoundException extends RuntimeException {
	public StockNotFoundException(String accountId, String sku) {
		super("Stock not found for accountId=%s and sku=%s".formatted(accountId, sku));
	}
}
