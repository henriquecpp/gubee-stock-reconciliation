package com.gubee.stock.reconciliation.adapter.out.persistence;

import com.gubee.stock.reconciliation.application.port.out.StockBalancePort;
import com.gubee.stock.reconciliation.domain.model.StockBalance;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
class JpaStockBalanceAdapter implements StockBalancePort {
	private final StockBalanceJpaRepository repository;

	JpaStockBalanceAdapter(StockBalanceJpaRepository repository) {
		this.repository = repository;
	}

	@Override
	public Optional<StockBalance> findByAccountIdAndSku(String accountId, String sku) {
		return repository.findByAccountIdAndSku(accountId, sku).map(StockBalanceEntity::toDomain);
	}

	@Override
	public Optional<StockBalance> lockByAccountIdAndSku(String accountId, String sku) {
		return repository.lockByAccountIdAndSku(accountId, sku).map(StockBalanceEntity::toDomain);
	}

	@Override
	public StockBalance save(StockBalance balance) {
		StockBalanceEntity entity = repository.findByAccountIdAndSku(balance.accountId(), balance.sku())
				.orElseGet(() -> new StockBalanceEntity(balance.accountId(), balance.sku(), balance.available(), balance.updatedAt()));
		entity.updateFrom(balance);
		return repository.saveAndFlush(entity).toDomain();
	}
}
