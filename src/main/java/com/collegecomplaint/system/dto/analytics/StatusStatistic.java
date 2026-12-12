package com.collegecomplaint.system.dto.analytics;

import com.collegecomplaint.system.entity.ComplaintStatus;

public record StatusStatistic(
		ComplaintStatus status,
		long count,
		double percentage) {
}
