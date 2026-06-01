package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.domain.model.StockBalance;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(
		name = "stock_balances",
		uniqueConstraints = @UniqueConstraint(name = "uk_stock_balances_account_sku", columnNames = {"account_id", "sku"})
)
class StockBalanceEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "account_id", nullable = false, length = 120)
	private String accountId;

	@Column(name = "sku", nullable = false, length = 160)
	private String sku;

	@Column(name = "available", nullable = false)
	private int available;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(name = "version", nullable = false)
	private long version;

	protected StockBalanceEntity() {
	}

	StockBalanceEntity(String accountId, String sku, int available, Instant updatedAt) {
		this.accountId = accountId;
		this.sku = sku;
		this.available = available;
		this.updatedAt = updatedAt;
	}

	StockBalance toDomain() {
		return new StockBalance(accountId, sku, available, updatedAt);
	}

	void updateFrom(StockBalance balance) {
		this.available = balance.available();
		this.updatedAt = balance.updatedAt();
	}
}
