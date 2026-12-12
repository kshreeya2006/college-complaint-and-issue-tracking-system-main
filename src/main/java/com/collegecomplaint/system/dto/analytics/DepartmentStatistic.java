package com.collegecomplaint.system.dto.analytics;

public record DepartmentStatistic(
		Long departmentId,
		String departmentName,
		long count,
		double percentage) {
}
