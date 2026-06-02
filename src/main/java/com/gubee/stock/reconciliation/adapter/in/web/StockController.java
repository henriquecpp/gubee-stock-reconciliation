package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.application.port.in.QueryStockUseCase;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Stocks")
class StockController {
	private final QueryStockUseCase queryStockUseCase;

	StockController(QueryStockUseCase queryStockUseCase) {
		this.queryStockUseCase = queryStockUseCase;
	}

	@GetMapping("/stocks/{accountId}/{sku}")
	@Operation(summary = "Get current stock balance by account and SKU")
	StockResponse getStock(@PathVariable String accountId, @PathVariable String sku) {
		return StockResponse.from(queryStockUseCase.getStock(accountId, sku));
	}

	@GetMapping("/stocks/{accountId}/{sku}/history")
	@Operation(summary = "Get stock audit history by account and SKU")
	List<StockHistoryResponse> getHistory(@PathVariable String accountId, @PathVariable String sku) {
		return queryStockUseCase.getHistory(accountId, sku)
				.stream()
				.map(StockHistoryResponse::from)
				.toList();
	}

	@GetMapping("/inconsistencies")
	@Operation(summary = "List events marked as inconsistent")
	List<EventSummaryResponse> getInconsistencies() {
		return queryStockUseCase.findEvents(EventStatus.INCONSISTENT)
				.stream()
				.map(EventSummaryResponse::from)
				.toList();
	}
}
