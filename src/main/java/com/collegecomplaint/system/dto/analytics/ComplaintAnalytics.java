package com.collegecomplaint.system.dto.analytics;

import java.time.LocalDate;
import java.util.List;

public record ComplaintAnalytics(
		AnalyticsPeriod period,
		LocalDate dateFrom,
		LocalDate dateThrough,
		ComplaintSummaryStatistics summary,
		List<CategoryStatistic> categoryDistribution,
		List<StatusStatistic> statusDistribution,
		List<MonthlyComplaintTrend> monthlyTrends,
		List<DepartmentStatistic> departmentDistribution,
		ResolutionFeedbackStatistics resolutionFeedback) {
}
