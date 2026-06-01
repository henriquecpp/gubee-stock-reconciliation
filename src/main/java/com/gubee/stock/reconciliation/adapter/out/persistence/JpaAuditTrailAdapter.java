package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.application.port.out.AuditTrailPort;
import com.gubee.stock.reconciliation.domain.model.AuditEntry;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class JpaAuditTrailAdapter implements AuditTrailPort {
	private final StockAuditEntryJpaRepository repository;

	JpaAuditTrailAdapter(StockAuditEntryJpaRepository repository) {
		this.repository = repository;
	}

	@Override
	public void append(AuditEntry entry) {
		repository.save(StockAuditEntryEntity.from(entry));
	}

	@Override
	public List<AuditEntry> findByStock(String accountId, String sku) {
		return repository.findByAccountIdAndSkuOrderByOccurredAtAscRecordedAtAsc(accountId, sku)
				.stream()
				.map(StockAuditEntryEntity::toDomain)
				.toList();
	}
}
