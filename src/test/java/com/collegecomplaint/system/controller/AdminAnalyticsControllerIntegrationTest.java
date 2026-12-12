package com.collegecomplaint.system.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.dto.analytics.AnalyticsPeriod;
import com.collegecomplaint.system.dto.analytics.ComplaintAnalytics;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintResolutionFeedback;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintResolutionFeedbackRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintAnalyticsService;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminAnalyticsControllerIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ComplaintAnalyticsService analyticsService;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private ComplaintHistoryRepository historyRepository;

	@Autowired
	private ComplaintResolutionFeedbackRepository feedbackRepository;

	@Autowired
	private UserRepository userRepository;

	@Test
	void adminCanAccessAnalyticsAndNavigationHighlightsCurrentPage() throws Exception {
		mockMvc.perform(get("/admin/analytics").session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Complaint Analytics")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin/analytics\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("is-active")));
	}

	@Test
	void studentCannotAccessAnalytics() throws Exception {
		mockMvc.perform(get("/admin/analytics")
						.session(authenticatedSession("analytics-student@example.edu", "STUDENT")))
				.andExpect(status().isForbidden());
	}

	@Test
	void departmentStaffCannotAccessAnalytics() throws Exception {
		mockMvc.perform(get("/admin/analytics")
						.session(authenticatedSession("analytics-staff@example.edu", "DEPARTMENT_STAFF")))
				.andExpect(status().isForbidden());
	}

	@Test
	void unauthenticatedRequestRedirectsToLogin() throws Exception {
		mockMvc.perform(get("/admin/analytics"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/login"));
	}

	@Test
	void missingPeriodDefaultsToAllTimeAndPassesActualAnalyticsDto() throws Exception {
		createComplaint(ComplaintStatus.RESOLVED, ComplaintCategory.ACADEMIC);
		ComplaintAnalytics expected = analyticsService.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null);

		MvcResult result = mockMvc.perform(get("/admin/analytics")
						.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Total complaints")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Resolved")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"category-chart\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"status-chart\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"monthly-chart\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"department-chart\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"feedback-chart\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("campuscareAnalytics")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("ACADEMIC")))
				.andReturn();

		assertNotNull(result.getModelAndView());
		assertEquals("ALL_TIME", result.getModelAndView().getModel().get("selectedPeriod"));
		ComplaintAnalytics actual = assertInstanceOf(
				ComplaintAnalytics.class, result.getModelAndView().getModel().get("analytics"));
		assertEquals(expected, actual);
		assertEquals(1, actual.summary().totalComplaints());
		assertEquals(1, actual.resolutionFeedback().pendingConfirmations());
	}

	@Test
	void everyPresetDateFilterIsAccepted() throws Exception {
		for (AnalyticsPeriod period : AnalyticsPeriod.values()) {
			if (period == AnalyticsPeriod.CUSTOM) {
				continue;
			}
			mockMvc.perform(get("/admin/analytics")
							.param("period", period.name())
							.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
					.andExpect(status().isOk())
					.andExpect(content().string(org.hamcrest.Matchers.containsString(period.name())));
		}
	}

	@Test
	void validCustomDateRangeIsAccepted() throws Exception {
		LocalDate start = LocalDate.now().minusDays(4);
		LocalDate end = LocalDate.now();

		MvcResult result = mockMvc.perform(get("/admin/analytics")
						.param("period", AnalyticsPeriod.CUSTOM.name())
						.param("startDate", start.toString())
						.param("endDate", end.toString())
						.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andReturn();

		ComplaintAnalytics analytics = (ComplaintAnalytics) result.getModelAndView().getModel().get("analytics");
		assertEquals(AnalyticsPeriod.CUSTOM, analytics.period());
		assertEquals(start, analytics.dateFrom());
		assertEquals(end, analytics.dateThrough());
	}

	@Test
	void invalidCustomRangeShowsUsefulErrorAndRetainsSelectedValues() throws Exception {
		MvcResult result = mockMvc.perform(get("/admin/analytics")
						.param("period", AnalyticsPeriod.CUSTOM.name())
						.param("startDate", "2026-12-10")
						.param("endDate", "2026-12-01")
						.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"The analytics start date must not be after the end date.")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"Showing All time results")))
				.andReturn();

		assertEquals("CUSTOM", result.getModelAndView().getModel().get("selectedPeriod"));
		assertEquals("2026-12-10", result.getModelAndView().getModel().get("startDateInput"));
		assertEquals("2026-12-01", result.getModelAndView().getModel().get("endDateInput"));
	}

	@Test
	void malformedCustomDateShowsUsefulError() throws Exception {
		mockMvc.perform(get("/admin/analytics")
						.param("period", AnalyticsPeriod.CUSTOM.name())
						.param("startDate", "not-a-date")
						.param("endDate", "2026-12-11")
						.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"Start date must use the YYYY-MM-DD format.")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"Showing All time results")));
	}

	@Test
	void unsupportedPeriodShowsUsefulErrorAndPreservesValue() throws Exception {
		MvcResult result = mockMvc.perform(get("/admin/analytics")
						.param("period", "FUTURE_WINDOW")
						.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"Choose one of the available analytics date filters.")))
				.andReturn();

		assertEquals("FUTURE_WINDOW", result.getModelAndView().getModel().get("selectedPeriod"));
		assertEquals(AnalyticsPeriod.ALL_TIME,
				result.getModelAndView().getModel().get("appliedPeriod"));
	}

	@Test
	void emptyDatabaseShowsHelpfulEmptyState() throws Exception {
		mockMvc.perform(get("/admin/analytics")
						.session(authenticatedSession("analytics-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"No complaint records match this reporting period yet.")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("0.0%")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"No resolution feedback records are available for this period.")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("id=\"feedback-chart\""))));
	}

	private void createComplaint(ComplaintStatus status, ComplaintCategory category) {
		User student = new User();
		student.setName("Analytics Dashboard Student");
		student.setEmail("analytics-dashboard-student@example.edu");
		student.setPassword("test-password");
		student.setRole(UserRole.STUDENT);
		student = userRepository.saveAndFlush(student);

		Complaint complaint = new Complaint();
		complaint.setTitle("Dashboard analytics test complaint");
		complaint.setDescription("A persisted complaint used to verify analytics model values.");
		complaint.setFinalCategory(category);
		complaint.setStatus(status);
		complaint.setSubmittedBy(student);
		complaint.setCreatedAt(LocalDateTime.now().minusDays(1));
		complaint.setUpdatedAt(complaint.getCreatedAt());
		complaint = complaintRepository.saveAndFlush(complaint);

		ComplaintHistory resolution = new ComplaintHistory();
		resolution.setComplaint(complaint);
		resolution.setPreviousStatus(ComplaintStatus.IN_PROGRESS);
		resolution.setNewStatus(ComplaintStatus.RESOLVED);
		resolution.setChangedAt(complaint.getCreatedAt());
		resolution = historyRepository.saveAndFlush(resolution);

		ComplaintResolutionFeedback pendingFeedback = new ComplaintResolutionFeedback();
		pendingFeedback.setComplaint(complaint);
		pendingFeedback.setResolutionHistory(resolution);
		feedbackRepository.saveAndFlush(pendingFeedback);
	}

	private MockHttpSession authenticatedSession(String email, String role) {
		TestingAuthenticationToken authentication = new TestingAuthenticationToken(
				email, null, "ROLE_" + role);
		authentication.setAuthenticated(true);
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
		return session;
	}
}
