package com.gubee.stock.reconciliation;

import com.gubee.stock.reconciliation.application.port.in.ProcessStockEventUseCase;
import com.gubee.stock.reconciliation.domain.model.EventProcessingResult;
import com.gubee.stock.reconciliation.domain.model.EventStatus;
import com.gubee.stock.reconciliation.domain.model.EventType;
import com.gubee.stock.reconciliation.domain.model.StockEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "spring.docker.compose.enabled=false")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = {
		"delete from stock_audit_entries",
		"delete from received_events",
		"delete from stock_balances"
})
class StockReconciliationIntegrationTests {
	private static final String ACCOUNT_ID = "account-001";
	private static final String SKU = "ABC-123";
	private static final String MARKETPLACE = "MERCADO_LIVRE";
	private static final Instant BASE_TIME = Instant.parse("2026-05-28T10:00:00Z");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private ProcessStockEventUseCase processStockEventUseCase;

	@Test
	void stockAdjustedSetsInitialStock() throws Exception {
		postEvent(stockAdjusted("evt-001", 10))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROCESSED"))
				.andExpect(jsonPath("$.currentStock").value(10));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(10));
	}

	@Test
	void orderCreatedDecrementsStock() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());

		postEvent(orderCreated("evt-002", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROCESSED"))
				.andExpect(jsonPath("$.currentStock").value(8));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(8));
	}

	@Test
	void orderCancelledRestoresStockOnce() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());
		postEvent(orderCreated("evt-002", "ML-123456", 2)).andExpect(status().isOk());

		postEvent(orderCancelled("evt-003", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROCESSED"))
				.andExpect(jsonPath("$.currentStock").value(10));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(10));
	}

	@Test
	void duplicatedEventIdIsIgnored() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());
		Map<String, Object> event = orderCreated("evt-002", "ML-123456", 2);

		postEvent(event).andExpect(status().isOk()).andExpect(jsonPath("$.currentStock").value(8));
		postEvent(event)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IGNORED"))
				.andExpect(jsonPath("$.currentStock").value(8));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(8));
	}

	@Test
	void duplicatedCancellationIsIgnoredByLogicalKey() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());
		postEvent(orderCreated("evt-002", "ML-123456", 2)).andExpect(status().isOk());
		postEvent(orderCancelled("evt-003", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.currentStock").value(10));

		postEvent(orderCancelled("evt-004", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IGNORED"))
				.andExpect(jsonPath("$.currentStock").value(10));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(10));
	}

	@Test
	void cancellationBeforeOrderStaysPendingAndIsReprocessedWhenOrderArrives() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());

		postEvent(orderCancelled("evt-002", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.currentStock").value(10));

		postEvent(orderCreated("evt-003", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROCESSED"))
				.andExpect(jsonPath("$.currentStock").value(10));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(10));
		mockMvc.perform(get("/events").param("status", "PENDING"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void concurrentOrdersDoNotCreateNegativeStock() throws Exception {
		processStockEventUseCase.process(new StockEvent(
				"evt-001",
				EventType.STOCK_ADJUSTED,
				BASE_TIME,
				null,
				ACCOUNT_ID,
				null,
				SKU,
				null,
				1,
				"initial",
				null
		));

		CountDownLatch start = new CountDownLatch(1);
		CountDownLatch done = new CountDownLatch(2);
		List<EventProcessingResult> results = java.util.Collections.synchronizedList(new ArrayList<>());
		try (var executor = Executors.newFixedThreadPool(2)) {
			executor.submit(() -> processConcurrentOrder(start, done, results, "evt-002", "ML-1"));
			executor.submit(() -> processConcurrentOrder(start, done, results, "evt-003", "ML-2"));
			start.countDown();
			done.await();
		}

		assertThat(results).hasSize(2);
		assertThat(results).extracting(EventProcessingResult::status)
				.containsExactlyInAnyOrder(EventStatus.PROCESSED, EventStatus.INCONSISTENT);
		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(0));
	}

	@Test
	void marketplaceRestoredAndOrderCancelledDoNotDoubleRestoreStock() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());
		postEvent(orderCreated("evt-002", "ML-123456", 2)).andExpect(status().isOk());

		postEvent(marketplaceStockRestored("evt-003", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROCESSED"))
				.andExpect(jsonPath("$.currentStock").value(10));
		postEvent(orderCancelled("evt-004", "ML-123456", 2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IGNORED"))
				.andExpect(jsonPath("$.currentStock").value(10));

		mockMvc.perform(get("/stocks/{accountId}/{sku}", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(10));
	}

	@Test
	void historyShowsAppliedAndNonAppliedEventsForAuditability() throws Exception {
		postEvent(stockAdjusted("evt-001", 10)).andExpect(status().isOk());
		postEvent(orderCreated("evt-002", "ML-123456", 2)).andExpect(status().isOk());
		postEvent(orderCreated("evt-002", "ML-123456", 2)).andExpect(status().isOk());

		mockMvc.perform(get("/stocks/{accountId}/{sku}/history", ACCOUNT_ID, SKU))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].eventId").value("evt-001"))
				.andExpect(jsonPath("$[0].delta").value(10))
				.andExpect(jsonPath("$[1].eventId").value("evt-002"))
				.andExpect(jsonPath("$[1].delta").value(-2));
	}

	private void processConcurrentOrder(
			CountDownLatch start,
			CountDownLatch done,
			List<EventProcessingResult> results,
			String eventId,
			String externalOrderId
	) {
		try {
			start.await();
			results.add(processStockEventUseCase.process(new StockEvent(
					eventId,
					EventType.ORDER_CREATED,
					BASE_TIME.plusSeconds(1),
					MARKETPLACE,
					ACCOUNT_ID,
					externalOrderId,
					SKU,
					1,
					null,
					null,
					null
			)));
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		} finally {
			done.countDown();
		}
	}

	private org.springframework.test.web.servlet.ResultActions postEvent(Map<String, Object> event) throws Exception {
		return mockMvc.perform(post("/events")
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(event)));
	}

	private Map<String, Object> stockAdjusted(String eventId, int available) {
		Map<String, Object> event = baseEvent(eventId, EventType.STOCK_ADJUSTED);
		event.put("available", available);
		event.put("reason", "manual_adjustment");
		return event;
	}

	private Map<String, Object> orderCreated(String eventId, String externalOrderId, int quantity) {
		Map<String, Object> event = orderEvent(eventId, EventType.ORDER_CREATED, externalOrderId);
		event.put("quantity", quantity);
		return event;
	}

	private Map<String, Object> orderCancelled(String eventId, String externalOrderId, int quantity) {
		Map<String, Object> event = orderEvent(eventId, EventType.ORDER_CANCELLED, externalOrderId);
		event.put("quantity", quantity);
		return event;
	}

	private Map<String, Object> marketplaceStockRestored(String eventId, String externalOrderId, int quantity) {
		Map<String, Object> event = orderEvent(eventId, EventType.MARKETPLACE_STOCK_RESTORED, externalOrderId);
		event.put("quantity", quantity);
		return event;
	}

	private Map<String, Object> orderEvent(String eventId, EventType type, String externalOrderId) {
		Map<String, Object> event = baseEvent(eventId, type);
		event.put("marketplace", MARKETPLACE);
		event.put("externalOrderId", externalOrderId);
		return event;
	}

	private Map<String, Object> baseEvent(String eventId, EventType type) {
		Map<String, Object> event = new LinkedHashMap<>();
		event.put("eventId", eventId);
		event.put("type", type.name());
		event.put("occurredAt", BASE_TIME.toString());
		event.put("accountId", ACCOUNT_ID);
		event.put("sku", SKU);
		return event;
	}
}
