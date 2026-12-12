package com.collegecomplaint.system.dto.analytics;

public record ComplaintSummaryStatistics(
		long totalComplaints,
		long resolvedComplaints,
		long submittedComplaints,
		long assignedComplaints,
		long inProgressComplaints,
		long rejectedComplaints,
		long activePendingComplaints,
		double resolutionPercentage,
		double activePercentage) {
}
