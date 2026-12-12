package com.collegecomplaint.system.dto.analytics;

import com.collegecomplaint.system.entity.ComplaintCategory;

public record CategoryStatistic(
		ComplaintCategory category,
		String label,
		long count,
		double percentage) {
}
