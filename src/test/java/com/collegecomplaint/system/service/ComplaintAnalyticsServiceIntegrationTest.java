package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.dto.analytics.AnalyticsPeriod;
import com.collegecomplaint.system.dto.analytics.CategoryStatistic;
import com.collegecomplaint.system.dto.analytics.ComplaintAnalytics;
import com.collegecomplaint.system.dto.analytics.DepartmentStatistic;
import com.collegecomplaint.system.dto.analytics.StatusStatistic;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintResolutionFeedback;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.ResolutionResponse;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintAnalyticsRepository;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.ComplaintResolutionFeedbackRepository;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;

@SpringBootTest
@Transactional
class ComplaintAnalyticsServiceIntegrationTest {

	private static final ZoneId TEST_ZONE = ZoneId.of("Asia/Kolkata");

	@Autowired
	private ComplaintAnalyticsService analyticsService;

	@Autowired
	private ComplaintAnalyticsRepository analyticsRepository;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private ComplaintHistoryRepository historyRepository;

	@Autowired
	private ComplaintResolutionFeedbackRepository feedbackRepository;

	@Autowired
	private DepartmentRepository departmentRepository;

	@Autowired
	private UserRepository userRepository;

	private User student;

	@BeforeEach
	void createStudent() {
		student = new User();
		student.setName("Analytics Test Student");
		student.setEmail("analytics-test@example.edu");
		student.setPassword("test-password");
		student.setRole(UserRole.STUDENT);
		student = userRepository.saveAndFlush(student);
	}

	@Test
	void aggregatesEveryStatusAndCategoryAndCalculatesCurrentResolutionRate() {
		Department academicSupport = createDepartment("Academic Support");
		Department campusFacilities = createDepartment("Campus Facilities");
		LocalDateTime submittedAt = LocalDateTime.of(2024, 3, 10, 10, 0);

		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.ACADEMIC, submittedAt, academicSupport);
		createComplaint(ComplaintStatus.ASSIGNED, ComplaintCategory.FACILITIES, submittedAt, campusFacilities);
		createComplaint(ComplaintStatus.IN_PROGRESS, ComplaintCategory.HOSTEL, submittedAt, campusFacilities);
		createComplaint(ComplaintStatus.RESOLVED, ComplaintCategory.FINANCE, submittedAt, null);
		createComplaint(ComplaintStatus.REJECTED, ComplaintCategory.IT, submittedAt, academicSupport);
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.OTHER, submittedAt, null);

		ComplaintAnalytics analytics = analyticsService.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null);
		var summary = analytics.summary();

		assertEquals(6, summary.totalComplaints());
		assertEquals(1, summary.resolvedComplaints());
		assertEquals(2, summary.submittedComplaints());
		assertEquals(1, summary.assignedComplaints());
		assertEquals(1, summary.inProgressComplaints());
		assertEquals(1, summary.rejectedComplaints());
		assertEquals(4, summary.activePendingComplaints());
		assertEquals(16.67, summary.resolutionPercentage());
		assertEquals(66.67, summary.activePercentage());

		Map<ComplaintStatus, Long> statuses = analytics.statusDistribution().stream()
				.collect(Collectors.toMap(StatusStatistic::status, StatusStatistic::count));
		assertEquals(ComplaintStatus.values().length, statuses.size());
		assertEquals(2, statuses.get(ComplaintStatus.SUBMITTED));
		assertEquals(1, statuses.get(ComplaintStatus.ASSIGNED));
		assertEquals(1, statuses.get(ComplaintStatus.IN_PROGRESS));
		assertEquals(1, statuses.get(ComplaintStatus.RESOLVED));
		assertEquals(1, statuses.get(ComplaintStatus.REJECTED));

		Map<ComplaintCategory, Long> categories = analytics.categoryDistribution().stream()
				.filter(statistic -> statistic.category() != null)
				.collect(Collectors.toMap(CategoryStatistic::category, CategoryStatistic::count));
		assertEquals(ComplaintCategory.values().length, categories.size());
		for (ComplaintCategory category : ComplaintCategory.values()) {
			assertEquals(1, categories.get(category));
		}
	}

	@Test
	void allTimePassesMySqlSupportedBoundsToEveryAggregationQuery() {
		ComplaintAnalyticsRepository repository = mock(ComplaintAnalyticsRepository.class);
		when(repository.countByStatusInCreatedAtRange(any(), any())).thenReturn(List.of());
		when(repository.countByCategoryInCreatedAtRange(any(), any())).thenReturn(List.of());
		when(repository.countBySubmissionMonthInCreatedAtRange(any(), any())).thenReturn(List.of());
		when(repository.countByAssignedDepartmentInCreatedAtRange(any(), any())).thenReturn(List.of());
		when(repository.countByResponseForComplaintCreatedAtRange(any(), any())).thenReturn(List.of());

		ComplaintAnalyticsService service = new ComplaintAnalyticsService(
				repository, Clock.fixed(Instant.parse("2026-07-31T12:00:00Z"), TEST_ZONE));
		service.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null);

		LocalDateTime mysqlMinimum = LocalDateTime.of(1000, 1, 1, 0, 0);
		LocalDateTime mysqlMaximum = LocalDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_000);
		ArgumentCaptor<LocalDateTime> starts = ArgumentCaptor.forClass(LocalDateTime.class);
		ArgumentCaptor<LocalDateTime> ends = ArgumentCaptor.forClass(LocalDateTime.class);

		verify(repository).countByStatusInCreatedAtRange(starts.capture(), ends.capture());
		verify(repository).countByCategoryInCreatedAtRange(starts.capture(), ends.capture());
		verify(repository).countBySubmissionMonthInCreatedAtRange(starts.capture(), ends.capture());
		verify(repository).countByAssignedDepartmentInCreatedAtRange(starts.capture(), ends.capture());
		verify(repository).countByResponseForComplaintCreatedAtRange(starts.capture(), ends.capture());

		assertEquals(5, starts.getAllValues().size());
		assertEquals(5, ends.getAllValues().size());
		assertTrue(starts.getAllValues().stream().allMatch(mysqlMinimum::equals));
		assertTrue(ends.getAllValues().stream().allMatch(value ->
				!value.isAfter(mysqlMaximum) && !value.isBefore(mysqlMinimum)));
		assertTrue(ends.getAllValues().stream().allMatch(mysqlMaximum::equals));
	}

	@Test
	void monthlyTrendsKeepSameMonthInDifferentYearsSeparate() {
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.ACADEMIC,
				LocalDateTime.of(2024, 12, 4, 9, 0), null);
		createComplaint(ComplaintStatus.RESOLVED, ComplaintCategory.IT,
				LocalDateTime.of(2025, 12, 8, 11, 0), null);
		createComplaint(ComplaintStatus.ASSIGNED, ComplaintCategory.HOSTEL,
				LocalDateTime.of(2025, 1, 15, 13, 0), null);

		var trends = analyticsService.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null).monthlyTrends();

		assertEquals(3, trends.size());
		assertEquals(2024, trends.get(0).year());
		assertEquals(12, trends.get(0).month());
		assertEquals(2025, trends.get(1).year());
		assertEquals(1, trends.get(1).month());
		assertEquals(2025, trends.get(2).year());
		assertEquals(12, trends.get(2).month());
	}

	@Test
	void departmentDistributionIncludesUnassignedComplaints() {
		Department department = createDepartment("Student Services");
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.ACADEMIC,
				LocalDateTime.of(2025, 2, 1, 9, 0), department);
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.FINANCE,
				LocalDateTime.of(2025, 2, 2, 9, 0), null);
		createComplaint(ComplaintStatus.ASSIGNED, ComplaintCategory.IT,
				LocalDateTime.of(2025, 2, 3, 9, 0), null);

		Map<String, DepartmentStatistic> departments = analyticsService
				.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null)
				.departmentDistribution().stream()
				.collect(Collectors.toMap(DepartmentStatistic::departmentName, Function.identity()));

		assertEquals(2, departments.size());
		assertEquals(1, departments.get("Student Services").count());
		assertEquals(2, departments.get("Unassigned").count());
		assertEquals(66.67, departments.get("Unassigned").percentage());
		assertNull(departments.get("Unassigned").departmentId());
	}

	@Test
	void feedbackCountsPendingAndBothResponsesByComplaintSubmissionDate() {
		LocalDateTime submission = LocalDateTime.of(2025, 5, 15, 10, 0);
		Complaint pending = createComplaint(ComplaintStatus.RESOLVED, ComplaintCategory.ACADEMIC, submission, null);
		Complaint confirmed = createComplaint(ComplaintStatus.RESOLVED, ComplaintCategory.HOSTEL, submission, null);
		Complaint notResolved = createComplaint(ComplaintStatus.IN_PROGRESS, ComplaintCategory.IT, submission, null);
		addFeedback(pending, null, null);
		addFeedback(confirmed, ResolutionResponse.CONFIRMED, LocalDateTime.of(2020, 1, 1, 0, 0));
		addFeedback(notResolved, ResolutionResponse.NOT_RESOLVED, LocalDateTime.of(2030, 1, 1, 0, 0));

		var feedback = analyticsService.getAnalytics(
				AnalyticsPeriod.CUSTOM, LocalDate.of(2025, 5, 15), LocalDate.of(2025, 5, 15))
				.resolutionFeedback();

		assertEquals(1, feedback.pendingConfirmations());
		assertEquals(1, feedback.confirmedResponses());
		assertEquals(1, feedback.notResolvedResponses());
	}

	@Test
	void emptyDatasetReturnsZeroStatisticsAndSafePercentages() {
		ComplaintAnalytics analytics = analyticsService.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null);

		assertEquals(0, analytics.summary().totalComplaints());
		assertEquals(0.0, analytics.summary().resolutionPercentage());
		assertEquals(0.0, analytics.summary().activePercentage());
		assertEquals(ComplaintStatus.values().length, analytics.statusDistribution().size());
		assertEquals(ComplaintCategory.values().length, analytics.categoryDistribution().size());
		assertEquals(0, analytics.monthlyTrends().size());
		assertEquals(0, analytics.departmentDistribution().size());
		assertEquals(0, analytics.resolutionFeedback().pendingConfirmations());
		assertEquals(0, analytics.resolutionFeedback().confirmedResponses());
		assertEquals(0, analytics.resolutionFeedback().notResolvedResponses());
	}

	@Test
	void customAndRollingDateRangesFilterBySubmissionDate() {
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.ACADEMIC,
				LocalDateTime.of(2025, 6, 1, 0, 0), null);
		createComplaint(ComplaintStatus.RESOLVED, ComplaintCategory.IT,
				LocalDateTime.of(2025, 6, 30, 23, 59, 59), null);
		createComplaint(ComplaintStatus.REJECTED, ComplaintCategory.OTHER,
				LocalDateTime.of(2025, 7, 1, 0, 0), null);

		ComplaintAnalytics custom = analyticsService.getAnalytics(
				AnalyticsPeriod.CUSTOM, LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 30));

		assertEquals(2, custom.summary().totalComplaints());
		assertEquals(LocalDate.of(2025, 6, 1), custom.dateFrom());
		assertEquals(LocalDate.of(2025, 6, 30), custom.dateThrough());

		Clock fixedClock = Clock.fixed(Instant.parse("2026-07-31T12:00:00Z"), TEST_ZONE);
		ComplaintAnalyticsService fixedClockService =
				new ComplaintAnalyticsService(analyticsRepository, fixedClock);
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.ACADEMIC,
				LocalDateTime.of(2026, 7, 25, 0, 0), null);
		createComplaint(ComplaintStatus.SUBMITTED, ComplaintCategory.ACADEMIC,
				LocalDateTime.of(2026, 7, 24, 23, 59, 59), null);

		ComplaintAnalytics lastSevenDays = fixedClockService.getAnalytics(
				AnalyticsPeriod.LAST_7_DAYS, null, null);
		ComplaintAnalytics lastThirtyDays = fixedClockService.getAnalytics(
				AnalyticsPeriod.LAST_30_DAYS, null, null);
		ComplaintAnalytics lastThreeMonths = fixedClockService.getAnalytics(
				AnalyticsPeriod.LAST_3_MONTHS, null, null);
		ComplaintAnalytics lastSixMonths = fixedClockService.getAnalytics(
				AnalyticsPeriod.LAST_6_MONTHS, null, null);
		ComplaintAnalytics academicYear = fixedClockService.getAnalytics(
				AnalyticsPeriod.THIS_ACADEMIC_YEAR, null, null);

		assertEquals(1, lastSevenDays.summary().totalComplaints());
		assertEquals(LocalDate.of(2026, 7, 25), lastSevenDays.dateFrom());
		assertEquals(LocalDate.of(2026, 7, 31), lastSevenDays.dateThrough());
		assertEquals(2, lastThirtyDays.summary().totalComplaints());
		assertEquals(LocalDate.of(2026, 7, 2), lastThirtyDays.dateFrom());
		assertEquals(LocalDate.of(2026, 7, 31), lastThirtyDays.dateThrough());
		assertEquals(2, lastThreeMonths.summary().totalComplaints());
		assertEquals(LocalDate.of(2026, 4, 30), lastThreeMonths.dateFrom());
		assertEquals(2, lastSixMonths.summary().totalComplaints());
		assertEquals(LocalDate.of(2026, 1, 31), lastSixMonths.dateFrom());
		assertEquals(LocalDate.of(2025, 8, 1), academicYear.dateFrom());
		assertEquals(LocalDate.of(2026, 7, 31), academicYear.dateThrough());
		assertEquals(2, academicYear.summary().totalComplaints());
	}

	@Test
	void rejectsMissingOrReversedCustomDateRanges() {
		assertThrows(IllegalArgumentException.class,
				() -> analyticsService.getAnalytics(AnalyticsPeriod.CUSTOM, null, LocalDate.now()));
		assertThrows(IllegalArgumentException.class,
				() -> analyticsService.getAnalytics(
						AnalyticsPeriod.CUSTOM, LocalDate.of(2025, 7, 1), LocalDate.of(2025, 6, 30)));
	}

	private Department createDepartment(String name) {
		Department department = new Department();
		department.setDepartmentName(name);
		return departmentRepository.saveAndFlush(department);
	}

	private Complaint createComplaint(
			ComplaintStatus status,
			ComplaintCategory category,
			LocalDateTime createdAt,
			Department assignedDepartment) {
		Complaint complaint = new Complaint();
		complaint.setTitle("Analytics complaint");
		complaint.setDescription("Complaint created for analytics aggregation.");
		complaint.setStatus(status);
		complaint.setFinalCategory(category);
		complaint.setAssignedDepartment(assignedDepartment);
		complaint.setSubmittedBy(student);
		complaint.setCreatedAt(createdAt);
		complaint.setUpdatedAt(createdAt);
		return complaintRepository.saveAndFlush(complaint);
	}

	private void addFeedback(Complaint complaint, ResolutionResponse response, LocalDateTime respondedAt) {
		ComplaintHistory resolution = new ComplaintHistory();
		resolution.setComplaint(complaint);
		resolution.setPreviousStatus(ComplaintStatus.IN_PROGRESS);
		resolution.setNewStatus(ComplaintStatus.RESOLVED);
		resolution.setChangedAt(complaint.getCreatedAt());
		resolution = historyRepository.saveAndFlush(resolution);

		ComplaintResolutionFeedback feedback = new ComplaintResolutionFeedback();
		feedback.setComplaint(complaint);
		feedback.setResolutionHistory(resolution);
		feedback.setResponse(response);
		feedback.setRespondedAt(respondedAt);
		feedbackRepository.saveAndFlush(feedback);
	}
}
