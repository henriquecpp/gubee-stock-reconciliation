package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.domain.model.EventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReceivedEventJpaRepository extends JpaRepository<ReceivedEventEntity, Long> {
	Optional<ReceivedEventEntity> findByEventId(String eventId);

	Optional<ReceivedEventEntity> findByLogicalKey(String logicalKey);

	Optional<ReceivedEventEntity> findFirstByStatusAndLogicalKeyOrderByReceivedAtAsc(EventStatus status, String logicalKey);

	List<ReceivedEventEntity> findTop100ByStatusOrderByReceivedAtAsc(EventStatus status);

	List<ReceivedEventEntity> findTop100ByOrderByReceivedAtDesc();
}
