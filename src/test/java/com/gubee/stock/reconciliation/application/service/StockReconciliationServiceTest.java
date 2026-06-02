package com.gubee.stock.reconciliation.application.service;

import com.gubee.stock.reconciliation.application.port.out.AuditTrailPort;
import com.gubee.stock.reconciliation.application.port.out.ProcessedEventPort;
import com.gubee.stock.reconciliation.application.port.out.StockBalancePort;
import com.gubee.stock.reconciliation.application.port.out.StockEventNotificationPort;
import com.gubee.stock.reconciliation.domain.model.AuditEntry;
import com.gubee.stock.reconciliation.domain.model.EventProcessedNotification;
import com.gubee.stock.reconciliation.domain.model.EventProcessingResult;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;
import com.gubee.stock.reconciliation.domain.model.StockBalance;
import com.gubee.stock.reconciliation.domain.model.StockEvent;
import com.gubee.stock.reconciliation.domain.model.StoredEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class StockReconciliationServiceTest {
	private static final String ACCOUNT_ID = "account-001";
	private static final String SKU = "ABC-123";
	private static final String MARKETPLACE = "MERCADO_LIVRE";
	private static final Instant BASE_TIME = Instant.parse("2026-05-28T10:00:00Z");

	private InMemoryProcessedEventPort eventPort;
	private InMemoryStockBalancePort stockPort;
	private InMemoryAuditTrailPort auditTrailPort;
	private StockReconciliationService service;

	@BeforeEach
	void setUp() {
		eventPort = new InMemoryProcessedEventPort();
		stockPort = new InMemoryStockBalancePort();
		auditTrailPort = new InMemoryAuditTrailPort();
		service = new StockReconciliationService(eventPort, stockPort, auditTrailPort, new NoopNotificationPort());
	}

	@Test
	void appliesAdjustmentOrderCancellationAndEventIdIdempotency() {
		assertThat(service.process(stockAdjusted("evt-001", 10)).currentStock()).isEqualTo(10);
		assertThat(service.process(orderCreated("evt-002", "ML-123456", 2)).currentStock()).isEqualTo(8);

		EventProcessingResult duplicatedEventId = service.process(orderCreated("evt-002", "ML-123456", 2));

		assertThat(duplicatedEventId.status()).isEqualTo(EventStatus.IGNORED);
		assertThat(duplicatedEventId.currentStock()).isEqualTo(8);
		assertThat(service.process(orderCancelled("evt-003", "ML-123456", 2)).currentStock()).isEqualTo(10);
		assertThat(stockPort.findByAccountIdAndSku(ACCOUNT_ID, SKU)).get().extracting(StockBalance::available).isEqualTo(10);
	}

	@Test
	void ignoresDuplicatedCancellationByLogicalOperation() {
		service.process(stockAdjusted("evt-001", 10));
		service.process(orderCreated("evt-002", "ML-123456", 2));
		service.process(orderCancelled("evt-003", "ML-123456", 2));

		EventProcessingResult duplicatedCancellation = service.process(orderCancelled("evt-004", "ML-123456", 2));

		assertThat(duplicatedCancellation.status()).isEqualTo(EventStatus.IGNORED);
		assertThat(duplicatedCancellation.currentStock()).isEqualTo(10);
		assertThat(stockPort.findByAccountIdAndSku(ACCOUNT_ID, SKU)).get().extracting(StockBalance::available).isEqualTo(10);
	}

	@Test
	void keepsCancellationPendingUntilMatchingOrderArrives() {
		service.process(stockAdjusted("evt-001", 10));

		EventProcessingResult pending = service.process(orderCancelled("evt-002", "ML-123456", 2));
		EventProcessingResult order = service.process(orderCreated("evt-003", "ML-123456", 2));

		assertThat(pending.status()).isEqualTo(EventStatus.PENDING);
		assertThat(order.status()).isEqualTo(EventStatus.PROCESSED);
		assertThat(order.currentStock()).isEqualTo(10);
		assertThat(eventPort.findByStatus(EventStatus.PENDING)).isEmpty();
		assertThat(eventPort.findByEventId("evt-002")).get().extracting(StoredEvent::status).isEqualTo(EventStatus.PROCESSED);
	}

	@Test
	void marketplaceRestoreAndCancellationShareTheSameReversalKey() {
		service.process(stockAdjusted("evt-001", 10));
		service.process(orderCreated("evt-002", "ML-123456", 2));
		service.process(marketplaceStockRestored("evt-003", "ML-123456", 2));

		EventProcessingResult cancellation = service.process(orderCancelled("evt-004", "ML-123456", 2));

		assertThat(cancellation.status()).isEqualTo(EventStatus.IGNORED);
		assertThat(cancellation.currentStock()).isEqualTo(10);
	}

	@Test
	void insufficientStockIsRecordedAsInconsistentWithoutNegativeBalance() {
		service.process(stockAdjusted("evt-001", 1));
		service.process(orderCreated("evt-002", "ML-1", 1));

		EventProcessingResult result = service.process(orderCreated("evt-003", "ML-2", 1));

		assertThat(result.status()).isEqualTo(EventStatus.INCONSISTENT);
		assertThat(result.currentStock()).isZero();
		assertThat(stockPort.findByAccountIdAndSku(ACCOUNT_ID, SKU)).get().extracting(StockBalance::available).isEqualTo(0);
	}

	private StockEvent stockAdjusted(String eventId, int available) {
		return new StockEvent(eventId, EventType.STOCK_ADJUSTED, BASE_TIME, null, ACCOUNT_ID, null, SKU, null, available, "manual_adjustment", null);
	}

	private StockEvent orderCreated(String eventId, String externalOrderId, int quantity) {
		return orderEvent(eventId, EventType.ORDER_CREATED, externalOrderId, quantity);
	}

	private StockEvent orderCancelled(String eventId, String externalOrderId, int quantity) {
		return orderEvent(eventId, EventType.ORDER_CANCELLED, externalOrderId, quantity);
	}

	private StockEvent marketplaceStockRestored(String eventId, String externalOrderId, int quantity) {
		return orderEvent(eventId, EventType.MARKETPLACE_STOCK_RESTORED, externalOrderId, quantity);
	}

	private StockEvent orderEvent(String eventId, EventType type, String externalOrderId, int quantity) {
		return new StockEvent(eventId, type, BASE_TIME.plusSeconds(1), MARKETPLACE, ACCOUNT_ID, externalOrderId, SKU, quantity, null, null, null);
	}

	private static final class InMemoryProcessedEventPort implements ProcessedEventPort {
		private final Map<String, StoredEvent> byEventId = new LinkedHashMap<>();
		private final Map<String, String> eventIdByLogicalKey = new HashMap<>();

		@Override
		public synchronized Optional<StoredEvent> findByEventId(String eventId) {
			return Optional.ofNullable(byEventId.get(eventId));
		}

		@Override
		public synchronized Optional<StoredEvent> findByLogicalKey(String logicalKey) {
			return Optional.ofNullable(eventIdByLogicalKey.get(logicalKey)).map(byEventId::get);
		}

		@Override
		public synchronized Optional<StoredEvent> findPendingByLogicalKey(String logicalKey) {
			return findByLogicalKey(logicalKey).filter(event -> event.status() == EventStatus.PENDING);
		}

		@Override
		public synchronized StoredEvent save(StoredEvent event) {
			if (byEventId.containsKey(event.eventId())) {
				throw new IllegalStateException("duplicated eventId " + event.eventId());
			}
			if (event.logicalKey() != null && eventIdByLogicalKey.containsKey(event.logicalKey())) {
				throw new IllegalStateException("duplicated logical key " + event.logicalKey());
			}
			byEventId.put(event.eventId(), event);
			if (event.logicalKey() != null) {
				eventIdByLogicalKey.put(event.logicalKey(), event.eventId());
			}
			return event;
		}

		@Override
		public synchronized StoredEvent updateStatus(String eventId, EventStatus status, String message) {
			StoredEvent updated = byEventId.get(eventId).withStatus(status, message);
			byEventId.put(eventId, updated);
			return updated;
		}

		@Override
		public synchronized List<StoredEvent> findByStatus(EventStatus status) {
			return byEventId.values().stream().filter(event -> event.status() == status).toList();
		}

		@Override
		public synchronized List<StoredEvent> findRecent() {
			return byEventId.values().stream()
					.sorted(Comparator.comparing(StoredEvent::receivedAt).reversed())
					.toList();
		}
	}

	private static final class InMemoryStockBalancePort implements StockBalancePort {
		private final Map<String, StockBalance> balances = new HashMap<>();

		@Override
		public synchronized Optional<StockBalance> findByAccountIdAndSku(String accountId, String sku) {
			return Optional.ofNullable(balances.get(key(accountId, sku)));
		}

		@Override
		public synchronized Optional<StockBalance> lockByAccountIdAndSku(String accountId, String sku) {
			return findByAccountIdAndSku(accountId, sku);
		}

		@Override
		public synchronized StockBalance save(StockBalance balance) {
			balances.put(key(balance.accountId(), balance.sku()), balance);
			return balance;
		}

		private String key(String accountId, String sku) {
			return accountId + "::" + sku;
		}
	}

	private static final class InMemoryAuditTrailPort implements AuditTrailPort {
		private final List<AuditEntry> entries = new ArrayList<>();

		@Override
		public synchronized void append(AuditEntry entry) {
			entries.add(entry);
		}

		@Override
		public synchronized List<AuditEntry> findByStock(String accountId, String sku) {
			return entries.stream()
					.filter(entry -> accountId.equals(entry.accountId()) && sku.equals(entry.sku()))
					.toList();
		}
	}

	private static final class NoopNotificationPort implements StockEventNotificationPort {
		@Override
		public void publish(EventProcessedNotification notification) {
		}
	}
}
