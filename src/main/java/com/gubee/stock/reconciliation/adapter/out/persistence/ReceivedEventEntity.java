package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;
import com.gubee.stock.reconciliation.domain.model.StoredEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(
		name = "received_events",
		uniqueConstraints = {
				@UniqueConstraint(name = "uk_received_events_event_id", columnNames = "event_id"),
				@UniqueConstraint(name = "uk_received_events_logical_key", columnNames = "logical_key")
		}
)
class ReceivedEventEntity {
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

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	@Column(name = "account_id", nullable = false, length = 120)
	private String accountId;

	@Column(name = "sku", nullable = false, length = 160)
	private String sku;

	@Column(name = "marketplace", length = 120)
	private String marketplace;

	@Column(name = "external_order_id", length = 160)
	private String externalOrderId;

	@Column(name = "quantity")
	private Integer quantity;

	@Column(name = "available")
	private Integer available;

	@Column(name = "quantity_sent")
	private Integer quantitySent;

	@Column(name = "reason", length = 500)
	private String reason;

	@Column(name = "logical_key", length = 700)
	private String logicalKey;

	@Column(name = "message", length = 1000)
	private String message;

	protected ReceivedEventEntity() {
	}

	private ReceivedEventEntity(StoredEvent event) {
		this.eventId = event.eventId();
		this.type = event.type();
		this.status = event.status();
		this.occurredAt = event.occurredAt();
		this.receivedAt = event.receivedAt();
		this.accountId = event.accountId();
		this.sku = event.sku();
		this.marketplace = event.marketplace();
		this.externalOrderId = event.externalOrderId();
		this.quantity = event.quantity();
		this.available = event.available();
		this.quantitySent = event.quantitySent();
		this.reason = event.reason();
		this.logicalKey = event.logicalKey();
		this.message = event.message();
	}

	static ReceivedEventEntity from(StoredEvent event) {
		return new ReceivedEventEntity(event);
	}

	StoredEvent toDomain() {
		return new StoredEvent(
				eventId,
				type,
				status,
				occurredAt,
				receivedAt,
				marketplace,
				accountId,
				externalOrderId,
				sku,
				quantity,
				available,
				reason,
				quantitySent,
				logicalKey,
				message
		);
	}

	void updateStatus(EventStatus status, String message) {
		this.status = status;
		this.message = message;
	}
}
