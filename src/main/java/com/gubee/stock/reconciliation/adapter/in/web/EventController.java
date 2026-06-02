package com.gubee.stock.reconciliation.adapter.in.web;

import com.gubee.stock.reconciliation.application.port.in.ProcessStockEventUseCase;
import com.gubee.stock.reconciliation.application.port.in.QueryStockUseCase;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.StockEvent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/events")
@Tag(name = "Events")
class EventController {
	private final ProcessStockEventUseCase processStockEventUseCase;
	private final QueryStockUseCase queryStockUseCase;

	EventController(ProcessStockEventUseCase processStockEventUseCase, QueryStockUseCase queryStockUseCase) {
		this.processStockEventUseCase = processStockEventUseCase;
		this.queryStockUseCase = queryStockUseCase;
	}

	@PostMapping
	@Operation(summary = "Receive and reconcile a stock/order event")
	EventResponse receive(@Valid @RequestBody StockEventRequest request) {
		StockEvent event = request.toCommand();
		try {
			return EventResponse.from(processStockEventUseCase.process(event));
		} catch (DataIntegrityViolationException concurrentDuplicate) {
			return EventResponse.from(processStockEventUseCase.process(event));
		}
	}

	@GetMapping
	@Operation(summary = "List received events, optionally filtered by status")
	List<EventSummaryResponse> findEvents(@RequestParam(required = false) EventStatus status) {
		return queryStockUseCase.findEvents(status)
				.stream()
				.map(EventSummaryResponse::from)
				.toList();
	}
}
