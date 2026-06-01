package com.gubee.stock.reconciliation.application.port.out;

import com.gubee.stock.reconciliation.domain.model.AuditEntry;

import java.util.List;

public interface AuditTrailPort {
	void append(AuditEntry entry);

	List<AuditEntry> findByStock(String accountId, String sku);
}
