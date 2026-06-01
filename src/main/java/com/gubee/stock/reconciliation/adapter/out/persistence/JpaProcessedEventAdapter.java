package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.application.port.out.ProcessedEventPort;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.StoredEvent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
class JpaProcessedEventAdapter implements ProcessedEventPort {
	private final ReceivedEventJpaRepository repository;

	JpaProcessedEventAdapter(ReceivedEventJpaRepository repository) {
		this.repository = repository;
	}

	@Override
	public Optional<StoredEvent> findByEventId(String eventId) {
		return repository.findByEventId(eventId).map(ReceivedEventEntity::toDomain);
	}

	@Override
	public Optional<StoredEvent> findByLogicalKey(String logicalKey) {
		return repository.findByLogicalKey(logicalKey).map(ReceivedEventEntity::toDomain);
	}

	@Override
	public Optional<StoredEvent> findPendingByLogicalKey(String logicalKey) {
		return repository.findFirstByStatusAndLogicalKeyOrderByReceivedAtAsc(EventStatus.PENDING, logicalKey)
				.map(ReceivedEventEntity::toDomain);
	}

	@Override
	public StoredEvent save(StoredEvent event) {
		return repository.saveAndFlush(ReceivedEventEntity.from(event)).toDomain();
	}

	@Override
	public StoredEvent updateStatus(String eventId, EventStatus status, String message) {
		ReceivedEventEntity entity = repository.findByEventId(eventId)
				.orElseThrow(() -> new IllegalStateException("Event not found: " + eventId));
		entity.updateStatus(status, message);
		return repository.saveAndFlush(entity).toDomain();
	}

	@Override
	public List<StoredEvent> findByStatus(EventStatus status) {
		return repository.findTop100ByStatusOrderByReceivedAtAsc(status)
				.stream()
				.map(ReceivedEventEntity::toDomain)
				.toList();
	}

	@Override
	public List<StoredEvent> findRecent() {
		return repository.findTop100ByOrderByReceivedAtDesc()
				.stream()
				.map(ReceivedEventEntity::toDomain)
				.toList();
	}
}
