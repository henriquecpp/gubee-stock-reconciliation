package com.gubee.stock.reconciliation.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StockBalanceJpaRepository extends JpaRepository<StockBalanceEntity, Long> {
	Optional<StockBalanceEntity> findByAccountIdAndSku(String accountId, String sku);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select stock from StockBalanceEntity stock where stock.accountId = :accountId and stock.sku = :sku")
	Optional<StockBalanceEntity> lockByAccountIdAndSku(@Param("accountId") String accountId, @Param("sku") String sku);
}
