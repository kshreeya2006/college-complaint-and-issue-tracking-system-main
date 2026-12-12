package com.collegecomplaint.system.dto.analytics;

public record MonthlyComplaintTrend(
		int year,
		int month,
		long count) {
}
