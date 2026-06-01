package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.domain.model.AuditEntry;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stock_audit_entries")
class StockAuditEntryEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "event_id", nullable = false, length = 160)
	private String eventId;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, length = 60)
	private EventType type;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 40)
	private EventStatus status;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@Column(name = "recorded_at", nullable = false)
	private Instant recordedAt;

	@Column(name = "account_id", nullable = false, length = 120)
	private String accountId;

	@Column(name = "sku", nullable = false, length = 160)
	private String sku;

	@Column(name = "marketplace", length = 120)
	private String marketplace;

	@Column(name = "external_order_id", length = 160)
	private String externalOrderId;

	@Column(name = "delta")
	private Integer delta;

	@Column(name = "balance_after")
	private Integer balanceAfter;

	@Column(name = "message", length = 1000)
	private String message;

	protected StockAuditEntryEntity() {
	}

	private StockAuditEntryEntity(AuditEntry entry) {
		this.eventId = entry.eventId();
		this.type = entry.type();
		this.status = entry.status();
		this.occurredAt = entry.occurredAt();
		this.recordedAt = entry.recordedAt();
		this.accountId = entry.accountId();
		this.sku = entry.sku();
		this.marketplace = entry.marketplace();
		this.externalOrderId = entry.externalOrderId();
		this.delta = entry.delta();
		this.balanceAfter = entry.balanceAfter();
		this.message = entry.message();
	}

	static StockAuditEntryEntity from(AuditEntry entry) {
		return new StockAuditEntryEntity(entry);
	}

	AuditEntry toDomain() {
		return new AuditEntry(
				eventId,
				type,
				status,
				occurredAt,
				recordedAt,
				accountId,
				sku,
				marketplace,
				externalOrderId,
				delta,
				balanceAfter,
				message
		);
	}
}
