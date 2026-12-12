package com.collegecomplaint.system.dto.analytics;

public record ResolutionFeedbackStatistics(
		long pendingConfirmations,
		long confirmedResponses,
		long notResolvedResponses) {
}
