package com.gubee.stock.reconciliation.application.port.in;

import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventView;
import com.gubee.stock.reconciliation.domain.model.StockHistoryEntry;
import com.gubee.stock.reconciliation.domain.model.StockView;

import java.util.List;

public interface QueryStockUseCase {
	StockView getStock(String accountId, String sku);

	List<StockHistoryEntry> getHistory(String accountId, String sku);

	List<EventView> findEvents(EventStatus status);
}
