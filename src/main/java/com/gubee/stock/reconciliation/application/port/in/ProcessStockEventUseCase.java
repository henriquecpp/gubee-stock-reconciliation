package com.gubee.stock.reconciliation.application.port.in;

import com.gubee.stock.reconciliation.domain.model.EventProcessingResult;
import com.gubee.stock.reconciliation.domain.model.StockEvent;

public interface ProcessStockEventUseCase {
	EventProcessingResult process(StockEvent event);
}
