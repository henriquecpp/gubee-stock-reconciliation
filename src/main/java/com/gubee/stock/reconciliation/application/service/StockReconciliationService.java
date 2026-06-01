package com.gubee.stock.reconciliation.application.service;

import com.gubee.stock.reconciliation.application.port.in.ProcessStockEventUseCase;
import com.gubee.stock.reconciliation.application.port.in.QueryStockUseCase;
import com.gubee.stock.reconciliation.application.port.out.AuditTrailPort;
import com.gubee.stock.reconciliation.application.port.out.ProcessedEventPort;
import com.gubee.stock.reconciliation.application.port.out.StockBalancePort;
import com.gubee.stock.reconciliation.application.port.out.StockEventNotificationPort;
import com.gubee.stock.reconciliation.domain.model.AuditEntry;
import com.gubee.stock.reconciliation.domain.model.EventProcessedNotification;
import com.gubee.stock.reconciliation.domain.model.EventProcessingResult;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventView;
import com.gubee.stock.reconciliation.domain.model.StockBalance;
import com.gubee.stock.reconciliation.domain.model.StockEvent;
import com.gubee.stock.reconciliation.domain.model.StockHistoryEntry;
import com.gubee.stock.reconciliation.domain.model.StockNotFoundException;
import com.gubee.stock.reconciliation.domain.model.StockView;
import com.gubee.stock.reconciliation.domain.model.StoredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class StockReconciliationService implements ProcessStockEventUseCase, QueryStockUseCase {
	private static final Logger log = LoggerFactory.getLogger(StockReconciliationService.class);

	private final ProcessedEventPort eventPort;
	private final StockBalancePort stockPort;
	private final AuditTrailPort auditTrailPort;
	private final StockEventNotificationPort notificationPort;

	public StockReconciliationService(
			ProcessedEventPort eventPort,
			StockBalancePort stockPort,
			AuditTrailPort auditTrailPort,
			StockEventNotificationPort notificationPort
	) {
		this.eventPort = eventPort;
		this.stockPort = stockPort;
		this.auditTrailPort = auditTrailPort;
		this.notificationPort = notificationPort;
	}

	@Override
	@Transactional
	public EventProcessingResult process(StockEvent event) {
		Optional<StoredEvent> eventAlreadyReceived = eventPort.findByEventId(event.eventId());
		if (eventAlreadyReceived.isPresent()) {
			return idempotentDuplicate(event, eventAlreadyReceived.get());
		}

		Instant receivedAt = Instant.now();
		String logicalKey = logicalKeyFor(event);
		if (logicalKey != null) {
			Optional<StoredEvent> logicalDuplicate = eventPort.findByLogicalKey(logicalKey);
			if (logicalDuplicate.isPresent()) {
				return recordIgnoredLogicalDuplicate(event, receivedAt, logicalDuplicate.get());
			}
		}

		return switch (event.type()) {
			case STOCK_ADJUSTED -> applyStockAdjusted(event, receivedAt);
			case ORDER_CREATED -> applyOrderCreated(event, receivedAt, logicalKey);
			case ORDER_CANCELLED, MARKETPLACE_STOCK_RESTORED -> applyOrderReversal(event, receivedAt, logicalKey);
			case STOCK_SYNC_SENT -> recordStockSync(event, receivedAt);
		};
	}

	@Override
	@Transactional(readOnly = true)
	public StockView getStock(String accountId, String sku) {
		return stockPort.findByAccountIdAndSku(accountId, sku)
				.map(StockView::from)
				.orElseThrow(() -> new StockNotFoundException(accountId, sku));
	}

	@Override
	@Transactional(readOnly = true)
	public List<StockHistoryEntry> getHistory(String accountId, String sku) {
		return auditTrailPort.findByStock(accountId, sku)
				.stream()
				.map(StockHistoryEntry::from)
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<EventView> findEvents(EventStatus status) {
		List<StoredEvent> events = status == null ? eventPort.findRecent() : eventPort.findByStatus(status);
		return events.stream().map(EventView::from).toList();
	}

	private EventProcessingResult idempotentDuplicate(StockEvent event, StoredEvent firstEvent) {
		Integer currentStock = currentStock(event);
		String message = "eventId already received with status %s".formatted(firstEvent.status());
		EventProcessingResult result = EventProcessingResult.of(event, EventStatus.IGNORED, currentStock, message);
		logResult(result);
		return result;
	}

	private EventProcessingResult recordIgnoredLogicalDuplicate(StockEvent event, Instant receivedAt, StoredEvent firstEvent) {
		String message = "logical duplicate of eventId %s".formatted(firstEvent.eventId());
		eventPort.save(StoredEvent.from(event, EventStatus.IGNORED, receivedAt, null, message));
		Integer currentStock = currentStock(event);
		auditTrailPort.append(AuditEntry.from(event, EventStatus.IGNORED, receivedAt, 0, currentStock, message));
		return complete(EventProcessingResult.of(event, EventStatus.IGNORED, currentStock, message));
	}

	private EventProcessingResult applyStockAdjusted(StockEvent event, Instant receivedAt) {
		int newAvailable = event.requiredAvailable();
		StockBalance previous = stockPort.lockByAccountIdAndSku(event.accountId(), event.sku()).orElse(null);
		int delta = previous == null ? newAvailable : newAvailable - previous.available();
		StockBalance updated = stockPort.save(new StockBalance(event.accountId(), event.sku(), newAvailable, receivedAt));
		String message = "stock adjusted to %d".formatted(newAvailable);

		eventPort.save(StoredEvent.from(event, EventStatus.PROCESSED, receivedAt, null, message));
		auditTrailPort.append(AuditEntry.from(event, EventStatus.PROCESSED, receivedAt, delta, updated.available(), message));
		return complete(EventProcessingResult.of(event, EventStatus.PROCESSED, updated.available(), message));
	}

	private EventProcessingResult applyOrderCreated(StockEvent event, Instant receivedAt, String logicalKey) {
		int quantity = event.requiredQuantity();
		Optional<StockBalance> balance = stockPort.lockByAccountIdAndSku(event.accountId(), event.sku());
		if (balance.isEmpty()) {
			return recordInconsistent(event, receivedAt, logicalKey, "stock was not initialized; order cannot decrement safely");
		}
		if (balance.get().available() < quantity) {
			String message = "insufficient stock: available=%d, requested=%d".formatted(balance.get().available(), quantity);
			return recordInconsistent(event, receivedAt, logicalKey, message);
		}

		StockBalance updated = stockPort.save(balance.get().withAvailable(balance.get().available() - quantity, receivedAt));
		String message = "order created; stock decremented by %d".formatted(quantity);
		eventPort.save(StoredEvent.from(event, EventStatus.PROCESSED, receivedAt, logicalKey, message));
		auditTrailPort.append(AuditEntry.from(event, EventStatus.PROCESSED, receivedAt, -quantity, updated.available(), message));

		StockBalance finalBalance = reprocessPendingReversal(event, updated, receivedAt);
		return complete(EventProcessingResult.of(event, EventStatus.PROCESSED, finalBalance.available(), message));
	}

	private EventProcessingResult applyOrderReversal(StockEvent event, Instant receivedAt, String logicalKey) {
		String orderCreatedKey = orderCreatedKey(event);
		Optional<StoredEvent> createdOrder = eventPort.findByLogicalKey(orderCreatedKey);
		if (createdOrder.isEmpty() || createdOrder.get().status() != EventStatus.PROCESSED) {
			String message = "waiting for matching ORDER_CREATED";
			eventPort.save(StoredEvent.from(event, EventStatus.PENDING, receivedAt, logicalKey, message));
			Integer currentStock = currentStock(event);
			auditTrailPort.append(AuditEntry.from(event, EventStatus.PENDING, receivedAt, 0, currentStock, message));
			return complete(EventProcessingResult.of(event, EventStatus.PENDING, currentStock, message));
		}

		return applyReversalNow(event, receivedAt, logicalKey, "order reversal; stock incremented by %d".formatted(event.requiredQuantity()));
	}

	private EventProcessingResult recordStockSync(StockEvent event, Instant receivedAt) {
		Integer currentStock = currentStock(event);
		String message = "stock sync sent to marketplace; current source balance was not changed";
		eventPort.save(StoredEvent.from(event, EventStatus.PROCESSED, receivedAt, null, message));
		auditTrailPort.append(AuditEntry.from(event, EventStatus.PROCESSED, receivedAt, 0, currentStock, message));
		return complete(EventProcessingResult.of(event, EventStatus.PROCESSED, currentStock, message));
	}

	private EventProcessingResult applyReversalNow(StockEvent event, Instant receivedAt, String logicalKey, String message) {
		int quantity = event.requiredQuantity();
		Optional<StockBalance> balance = stockPort.lockByAccountIdAndSku(event.accountId(), event.sku());
		if (balance.isEmpty()) {
			return recordInconsistent(event, receivedAt, logicalKey, "stock balance missing while applying order reversal");
		}
		StockBalance updated = stockPort.save(balance.get().withAvailable(balance.get().available() + quantity, receivedAt));
		eventPort.save(StoredEvent.from(event, EventStatus.PROCESSED, receivedAt, logicalKey, message));
		auditTrailPort.append(AuditEntry.from(event, EventStatus.PROCESSED, receivedAt, quantity, updated.available(), message));
		return complete(EventProcessingResult.of(event, EventStatus.PROCESSED, updated.available(), message));
	}

	private StockBalance reprocessPendingReversal(StockEvent createdOrder, StockBalance currentBalance, Instant receivedAt) {
		String reversalKey = orderReversalKey(createdOrder);
		Optional<StoredEvent> pending = eventPort.findPendingByLogicalKey(reversalKey);
		if (pending.isEmpty()) {
			return currentBalance;
		}

		StockEvent pendingEvent = pending.get().toStockEvent();
		int quantity = pendingEvent.requiredQuantity();
		StockBalance locked = stockPort.lockByAccountIdAndSku(pendingEvent.accountId(), pendingEvent.sku()).orElse(currentBalance);
		StockBalance updated = stockPort.save(locked.withAvailable(locked.available() + quantity, receivedAt));
		String message = "processed after matching ORDER_CREATED %s was received".formatted(createdOrder.eventId());
		eventPort.updateStatus(pendingEvent.eventId(), EventStatus.PROCESSED, message);
		auditTrailPort.append(AuditEntry.from(pendingEvent, EventStatus.PROCESSED, receivedAt, quantity, updated.available(), message));
		publishAfterCommit(EventProcessingResult.of(pendingEvent, EventStatus.PROCESSED, updated.available(), message));
		return updated;
	}

	private EventProcessingResult recordInconsistent(StockEvent event, Instant receivedAt, String logicalKey, String message) {
		eventPort.save(StoredEvent.from(event, EventStatus.INCONSISTENT, receivedAt, logicalKey, message));
		Integer currentStock = currentStock(event);
		auditTrailPort.append(AuditEntry.from(event, EventStatus.INCONSISTENT, receivedAt, 0, currentStock, message));
		return complete(EventProcessingResult.of(event, EventStatus.INCONSISTENT, currentStock, message));
	}

	private EventProcessingResult complete(EventProcessingResult result) {
		logResult(result);
		publishAfterCommit(result);
		return result;
	}

	private void publishAfterCommit(EventProcessingResult result) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					publishSafely(result);
				}
			});
			return;
		}
		publishSafely(result);
	}

	private void publishSafely(EventProcessingResult result) {
		try {
			notificationPort.publish(EventProcessedNotification.from(result, Instant.now()));
		} catch (RuntimeException exception) {
			log.warn("failed to publish stock reconciliation notification for eventId={}", result.eventId(), exception);
		}
	}

	private void logResult(EventProcessingResult result) {
		log.atInfo()
				.addKeyValue("eventId", result.eventId())
				.addKeyValue("type", result.type())
				.addKeyValue("status", result.status())
				.addKeyValue("accountId", result.accountId())
				.addKeyValue("sku", result.sku())
				.log("stock event processed");
	}

	private Integer currentStock(StockEvent event) {
		return stockPort.findByAccountIdAndSku(event.accountId(), event.sku())
				.map(StockBalance::available)
				.orElse(null);
	}

	private String logicalKeyFor(StockEvent event) {
		return switch (event.type()) {
			case ORDER_CREATED -> orderCreatedKey(event);
			case ORDER_CANCELLED, MARKETPLACE_STOCK_RESTORED -> orderReversalKey(event);
			case STOCK_ADJUSTED, STOCK_SYNC_SENT -> null;
		};
	}

	private String orderCreatedKey(StockEvent event) {
		return "order-created:%s:%s:%s:%s".formatted(event.marketplace(), event.accountId(), event.externalOrderId(), event.sku());
	}

	private String orderReversalKey(StockEvent event) {
		return "order-reversal:%s:%s:%s:%s".formatted(event.marketplace(), event.accountId(), event.externalOrderId(), event.sku());
	}
}
