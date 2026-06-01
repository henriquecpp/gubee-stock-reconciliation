package com.gubee.stock.reconciliation.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockAuditEntryJpaRepository extends JpaRepository<StockAuditEntryEntity, Long> {
	List<StockAuditEntryEntity> findByAccountIdAndSkuOrderByOccurredAtAscRecordedAtAsc(String accountId, String sku);
}
