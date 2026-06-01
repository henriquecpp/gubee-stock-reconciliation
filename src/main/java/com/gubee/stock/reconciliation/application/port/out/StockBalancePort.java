package com.gubee.stock.reconciliation.application.port.out;

import com.gubee.stock.reconciliation.domain.model.StockBalance;

import java.util.Optional;

public interface StockBalancePort {
	Optional<StockBalance> findByAccountIdAndSku(String accountId, String sku);

	Optional<StockBalance> lockByAccountIdAndSku(String accountId, String sku);

	StockBalance save(StockBalance balance);
}
