package com.collegecomplaint.system.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.dto.analytics.AnalyticsPeriod;
import com.collegecomplaint.system.dto.analytics.CategoryStatistic;
import com.collegecomplaint.system.dto.analytics.ComplaintAnalytics;
import com.collegecomplaint.system.dto.analytics.ComplaintSummaryStatistics;
import com.collegecomplaint.system.dto.analytics.DepartmentStatistic;
import com.collegecomplaint.system.dto.analytics.MonthlyComplaintTrend;
import com.collegecomplaint.system.dto.analytics.ResolutionFeedbackStatistics;
import com.collegecomplaint.system.dto.analytics.StatusStatistic;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.ResolutionResponse;
import com.collegecomplaint.system.repository.ComplaintAnalyticsRepository;

@Service
@Transactional(readOnly = true)
public class ComplaintAnalyticsService {

	private static final LocalDateTime MYSQL_MINIMUM_DATE = LocalDateTime.of(1000, 1, 1, 0, 0);
	// MySQL DATETIME supports at most six fractional-second digits.
	private static final LocalDateTime MYSQL_MAXIMUM_DATE =
			LocalDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_000);
	private static final MonthDay ACADEMIC_YEAR_START = MonthDay.of(8, 1);

	private final ComplaintAnalyticsRepository analyticsRepository;
	private final Clock clock;

	@Autowired
	public ComplaintAnalyticsService(ComplaintAnalyticsRepository analyticsRepository) {
		this(analyticsRepository, Clock.systemDefaultZone());
	}

	ComplaintAnalyticsService(ComplaintAnalyticsRepository analyticsRepository, Clock clock) {
		this.analyticsRepository = analyticsRepository;
		this.clock = clock;
	}

	/**
	 * Aggregates complaint feedback by the linked complaint's submission date,
	 * not by the date the student responded. Boundaries are local calendar days
	 * in the same JVM-default timezone used by existing LocalDateTime timestamps.
	 */
	public ComplaintAnalytics getAnalytics(
			AnalyticsPeriod period, LocalDate customStart, LocalDate customEnd) {
		if (period == null) {
			throw new IllegalArgumentException("An analytics period is required.");
		}

		DateWindow window = resolveWindow(period, customStart, customEnd);
		List<ComplaintAnalyticsRepository.StatusCount> statusRows =
				analyticsRepository.countByStatusInCreatedAtRange(window.startInclusive(), window.endInclusive());
		List<ComplaintAnalyticsRepository.CategoryCount> categoryRows =
				analyticsRepository.countByCategoryInCreatedAtRange(window.startInclusive(), window.endInclusive());
		List<ComplaintAnalyticsRepository.MonthlyCount> monthlyRows =
				analyticsRepository.countBySubmissionMonthInCreatedAtRange(
						window.startInclusive(), window.endInclusive());
		List<ComplaintAnalyticsRepository.DepartmentCount> departmentRows =
				analyticsRepository.countByAssignedDepartmentInCreatedAtRange(
						window.startInclusive(), window.endInclusive());
		List<ComplaintAnalyticsRepository.FeedbackResponseCount> feedbackRows =
				analyticsRepository.countByResponseForComplaintCreatedAtRange(
						window.startInclusive(), window.endInclusive());

		Map<ComplaintStatus, Long> countsByStatus = new EnumMap<>(ComplaintStatus.class);
		for (ComplaintAnalyticsRepository.StatusCount row : statusRows) {
			countsByStatus.put(row.getStatus(), row.getComplaintCount());
		}

		long submitted = count(countsByStatus, ComplaintStatus.SUBMITTED);
		long assigned = count(countsByStatus, ComplaintStatus.ASSIGNED);
		long inProgress = count(countsByStatus, ComplaintStatus.IN_PROGRESS);
		long resolved = count(countsByStatus, ComplaintStatus.RESOLVED);
		long rejected = count(countsByStatus, ComplaintStatus.REJECTED);
		long total = submitted + assigned + inProgress + resolved + rejected;
		long activePending = submitted + assigned + inProgress;

		ComplaintSummaryStatistics summary = new ComplaintSummaryStatistics(
				total,
				resolved,
				submitted,
				assigned,
				inProgress,
				rejected,
				activePending,
				percentage(resolved, total),
				percentage(activePending, total));

		List<StatusStatistic> statusDistribution = new ArrayList<>();
		for (ComplaintStatus status : ComplaintStatus.values()) {
			long count = count(countsByStatus, status);
			statusDistribution.add(new StatusStatistic(status, count, percentage(count, total)));
		}

		Map<ComplaintCategory, Long> countsByCategory = new EnumMap<>(ComplaintCategory.class);
		long uncategorizedCount = 0;
		for (ComplaintAnalyticsRepository.CategoryCount row : categoryRows) {
			if (row.getCategory() == null) {
				uncategorizedCount = row.getComplaintCount();
			} else {
				countsByCategory.put(row.getCategory(), row.getComplaintCount());
			}
		}

		List<CategoryStatistic> categoryDistribution = new ArrayList<>();
		for (ComplaintCategory category : ComplaintCategory.values()) {
			long count = countsByCategory.getOrDefault(category, 0L);
			categoryDistribution.add(new CategoryStatistic(
					category, category.name(), count, percentage(count, total)));
		}
		if (uncategorizedCount > 0) {
			categoryDistribution.add(new CategoryStatistic(
					null, "Uncategorized", uncategorizedCount, percentage(uncategorizedCount, total)));
		}

		List<MonthlyComplaintTrend> monthlyTrends = monthlyRows.stream()
				.map(row -> new MonthlyComplaintTrend(
						row.getComplaintYear(), row.getComplaintMonth(), row.getComplaintCount()))
				.toList();

		List<DepartmentStatistic> departmentDistribution = departmentRows.stream()
				.map(row -> new DepartmentStatistic(
						row.getDepartmentId(),
						row.getDepartmentName() == null ? "Unassigned" : row.getDepartmentName(),
						row.getComplaintCount(),
						percentage(row.getComplaintCount(), total)))
				.toList();

		long pendingFeedback = 0;
		long confirmedFeedback = 0;
		long notResolvedFeedback = 0;
		for (ComplaintAnalyticsRepository.FeedbackResponseCount row : feedbackRows) {
			if (row.getResponse() == null) {
				pendingFeedback = row.getFeedbackCount();
			} else if (row.getResponse() == ResolutionResponse.CONFIRMED) {
				confirmedFeedback = row.getFeedbackCount();
			} else if (row.getResponse() == ResolutionResponse.NOT_RESOLVED) {
				notResolvedFeedback = row.getFeedbackCount();
			}
		}

		return new ComplaintAnalytics(
				period,
				window.dateFrom(),
				window.dateThrough(),
				summary,
				List.copyOf(categoryDistribution),
				List.copyOf(statusDistribution),
				monthlyTrends,
				departmentDistribution,
				new ResolutionFeedbackStatistics(
						pendingFeedback, confirmedFeedback, notResolvedFeedback));
	}

	private DateWindow resolveWindow(AnalyticsPeriod period, LocalDate customStart, LocalDate customEnd) {
		if (period == AnalyticsPeriod.ALL_TIME) {
			return new DateWindow(MYSQL_MINIMUM_DATE, MYSQL_MAXIMUM_DATE, null, null);
		}

		LocalDate today = LocalDate.now(clock);
		LocalDate start;
		LocalDate end = today;
		switch (period) {
			case LAST_7_DAYS -> start = today.minusDays(6);
			case LAST_30_DAYS -> start = today.minusDays(29);
			case LAST_3_MONTHS -> start = today.minusMonths(3);
			case LAST_6_MONTHS -> start = today.minusMonths(6);
			case THIS_ACADEMIC_YEAR -> {
				int academicYear = today.getMonthValue() >= ACADEMIC_YEAR_START.getMonthValue()
						? today.getYear() : today.getYear() - 1;
				start = ACADEMIC_YEAR_START.atYear(academicYear);
			}
			case CUSTOM -> {
				if (customStart == null || customEnd == null) {
					throw new IllegalArgumentException("Both dates are required for a custom analytics range.");
				}
				if (customStart.isAfter(customEnd)) {
					throw new IllegalArgumentException("The analytics start date must not be after the end date.");
				}
				start = customStart;
				end = customEnd;
			}
			default -> throw new IllegalArgumentException("Unsupported analytics period: " + period);
		}

		return new DateWindow(
				start.atStartOfDay(),
				end.atTime(LocalTime.MAX),
				start,
				end);
	}

	private long count(Map<ComplaintStatus, Long> countsByStatus, ComplaintStatus status) {
		return countsByStatus.getOrDefault(status, 0L);
	}

	private double percentage(long numerator, long denominator) {
		if (denominator == 0) {
			return 0.0;
		}
		return Math.round((double) numerator * 10_000 / denominator) / 100.0;
	}

	private record DateWindow(
			LocalDateTime startInclusive,
			LocalDateTime endInclusive,
			LocalDate dateFrom,
			LocalDate dateThrough) {
	}
}
