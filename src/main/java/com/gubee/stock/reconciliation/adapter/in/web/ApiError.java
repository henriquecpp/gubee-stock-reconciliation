package com.gubee.stock.reconciliation.adapter.in.web;

import java.time.Instant;

public record ApiError(Instant timestamp, int status, String error, String message) {
	static ApiError of(int status, String error, String message) {
		return new ApiError(Instant.now(), status, error, message);
	}
}
