package com.gubee.stock.reconciliation.application.port.out;

import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.StoredEvent;

import java.util.List;
import java.util.Optional;

public interface ProcessedEventPort {
	Optional<StoredEvent> findByEventId(String eventId);

	Optional<StoredEvent> findByLogicalKey(String logicalKey);

	Optional<StoredEvent> findPendingByLogicalKey(String logicalKey);

	StoredEvent save(StoredEvent event);

	StoredEvent updateStatus(String eventId, EventStatus status, String message);

	List<StoredEvent> findByStatus(EventStatus status);

	List<StoredEvent> findRecent();
}
