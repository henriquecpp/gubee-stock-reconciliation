package com.gubee.stock.reconciliation;

import org.springframework.boot.SpringApplication;

public class TestGubeeStockReconciliationApplication {

	public static void main(String[] args) {
		SpringApplication.from(GubeeStockReconciliationApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
