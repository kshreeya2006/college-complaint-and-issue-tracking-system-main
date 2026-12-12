package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintResolutionFeedback;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.ResolutionResponse;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.ComplaintResolutionFeedbackRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintService.ResolutionFeedbackResult;
import com.collegecomplaint.system.service.ComplaintService.StatusUpdateResult;

@SpringBootTest
@AutoConfigureMockMvc
class ComplaintResolutionFeedbackIntegrationTest {

	@Autowired
	private ComplaintService complaintService;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private ComplaintHistoryRepository historyRepository;

	@Autowired
	private ComplaintResolutionFeedbackRepository feedbackRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private MockMvc mockMvc;

	private final List<Long> complaintIds = new ArrayList<>();
	private final List<Long> userIds = new ArrayList<>();

	@AfterEach
	void removeTestRecords() {
		for (Long complaintId : complaintIds) {
			feedbackRepository.deleteAll(
					feedbackRepository.findAllByComplaint_IdOrderByResolutionHistory_ChangedAtAsc(complaintId));
			historyRepository.deleteAll(historyRepository.findByComplaint_IdOrderByChangedAtAsc(complaintId));
			complaintRepository.deleteById(complaintId);
		}
		for (Long userId : userIds) {
			userRepository.deleteById(userId);
		}
	}

	@Test
	void resolvingCreatesPendingFeedbackLinkedToItsHistoryAndSameStatusDoesNotCreateAnother() {
		Fixture fixture = createFixture();

		assertEquals(StatusUpdateResult.UPDATED, resolve(fixture));
		List<ComplaintResolutionFeedback> feedbacks = feedbackFor(fixture.complaint());
		assertEquals(1, feedbacks.size());
		ComplaintResolutionFeedback feedback = feedbacks.get(0);
		assertEquals(ComplaintStatus.RESOLVED, feedback.getResolutionHistory().getNewStatus());
		assertEquals(ComplaintStatus.IN_PROGRESS, feedback.getResolutionHistory().getPreviousStatus());
		assertEquals(fixture.complaint().getId(), feedback.getComplaint().getId());
		assertNull(feedback.getResponse());
		assertNull(feedback.getRespondedAt());

		assertEquals(StatusUpdateResult.UNCHANGED, complaintService.updateStatus(
				fixture.complaint().getId(), ComplaintStatus.RESOLVED,
				"Updated admin note while keeping the status.", fixture.admin().getEmail()));
		assertEquals(1, feedbackFor(fixture.complaint()).size());
		assertEquals(2, historyRepository
				.findByComplaint_IdOrderByChangedAtAsc(fixture.complaint().getId()).size());
	}

	@Test
	void confirmedResponseIsTimestampedAndDoesNotChangeStatusOrAddHistory() {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);
		int historyCount = historyRepository
				.findByComplaint_IdOrderByChangedAtAsc(fixture.complaint().getId()).size();

		assertEquals(ResolutionFeedbackResult.CONFIRMED, respond(
				fixture, feedback, ResolutionResponse.CONFIRMED));

		ComplaintResolutionFeedback savedFeedback = feedbackRepository.findById(feedback.getId()).orElseThrow();
		assertEquals(ResolutionResponse.CONFIRMED, savedFeedback.getResponse());
		assertNotNull(savedFeedback.getRespondedAt());
		assertEquals(ComplaintStatus.RESOLVED,
				complaintRepository.findById(fixture.complaint().getId()).orElseThrow().getStatus());
		assertEquals(historyCount, historyRepository
				.findByComplaint_IdOrderByChangedAtAsc(fixture.complaint().getId()).size());
	}

	@Test
	void notResolvedResponseReopensComplaintAndRecordsStudentAsActor() {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);

		assertEquals(ResolutionFeedbackResult.REOPENED, respond(
				fixture, feedback, ResolutionResponse.NOT_RESOLVED));

		Complaint reopened = complaintRepository.findById(fixture.complaint().getId()).orElseThrow();
		assertEquals(ComplaintStatus.IN_PROGRESS, reopened.getStatus());
		ComplaintHistory reopening = historyRepository
				.findByComplaint_IdOrderByChangedAtAsc(reopened.getId()).get(2);
		assertEquals(ComplaintStatus.RESOLVED, reopening.getPreviousStatus());
		assertEquals(ComplaintStatus.IN_PROGRESS, reopening.getNewStatus());
		assertEquals(fixture.student().getId(), reopening.getChangedBy().getId());
		assertTrue(reopening.getRemarks().contains("not resolved"));
		ComplaintResolutionFeedback savedFeedback = feedbackRepository.findById(feedback.getId()).orElseThrow();
		assertEquals(ResolutionResponse.NOT_RESOLVED, savedFeedback.getResponse());
		assertNotNull(savedFeedback.getRespondedAt());
	}

	@Test
	void studentCannotRespondToAnotherStudentsComplaint() {
		Fixture ownerFixture = createFixture();
		Fixture otherStudent = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(ownerFixture);

		assertEquals(ResolutionFeedbackResult.NOT_OWNER, complaintService.respondToResolutionFeedback(
				ownerFixture.complaint().getId(), feedback.getId(), ResolutionResponse.CONFIRMED,
				otherStudent.student().getEmail()));
		assertNull(feedbackRepository.findById(feedback.getId()).orElseThrow().getResponse());
	}

	@Test
	void secondResponseToTheSameCycleIsRejected() {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);

		assertEquals(ResolutionFeedbackResult.CONFIRMED, respond(
				fixture, feedback, ResolutionResponse.CONFIRMED));
		assertEquals(ResolutionFeedbackResult.ALREADY_ANSWERED, respond(
				fixture, feedback, ResolutionResponse.NOT_RESOLVED));
		assertEquals(ComplaintStatus.RESOLVED,
				complaintRepository.findById(fixture.complaint().getId()).orElseThrow().getStatus());
	}

	@Test
	void responseIsRejectedAfterComplaintLeavesResolvedStatus() {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);
		assertEquals(StatusUpdateResult.UPDATED, complaintService.updateStatus(
				fixture.complaint().getId(), ComplaintStatus.IN_PROGRESS,
				"Work resumed.", fixture.admin().getEmail()));

		assertEquals(ResolutionFeedbackResult.NOT_CURRENTLY_RESOLVED, respond(
				fixture, feedback, ResolutionResponse.CONFIRMED));
		assertNull(feedbackRepository.findById(feedback.getId()).orElseThrow().getResponse());
	}

	@Test
	void resolvingAgainAfterReopeningCreatesANewFeedbackCycle() {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback firstCycle = resolveAndGetFeedback(fixture);
		assertEquals(ResolutionFeedbackResult.REOPENED, respond(
				fixture, firstCycle, ResolutionResponse.NOT_RESOLVED));

		assertEquals(StatusUpdateResult.UPDATED, resolve(fixture));

		List<ComplaintResolutionFeedback> cycles = feedbackFor(fixture.complaint());
		assertEquals(2, cycles.size());
		ComplaintResolutionFeedback previousCycle = feedbackRepository.findById(firstCycle.getId()).orElseThrow();
		ComplaintResolutionFeedback currentCycle = cycles.stream()
				.filter(cycle -> !cycle.getId().equals(firstCycle.getId()))
				.findFirst()
				.orElseThrow();
		assertNotEquals(previousCycle.getResolutionHistory().getId(),
				currentCycle.getResolutionHistory().getId());
		assertEquals(ResolutionResponse.NOT_RESOLVED, previousCycle.getResponse());
		assertNull(currentCycle.getResponse());
	}

	@Test
	void concurrentResponsesAllowOnlyOneResponseForTheCycle() throws Exception {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			Future<ResolutionFeedbackResult> confirmed = executor.submit(() -> {
				ready.countDown();
				start.await();
				return respond(fixture, feedback, ResolutionResponse.CONFIRMED);
			});
			Future<ResolutionFeedbackResult> notResolved = executor.submit(() -> {
				ready.countDown();
				start.await();
				return respond(fixture, feedback, ResolutionResponse.NOT_RESOLVED);
			});
			assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
			start.countDown();

			ResolutionFeedbackResult first = confirmed.get();
			ResolutionFeedbackResult second = notResolved.get();
			int successfulResponses = (first == ResolutionFeedbackResult.CONFIRMED
					|| first == ResolutionFeedbackResult.REOPENED ? 1 : 0)
					+ (second == ResolutionFeedbackResult.CONFIRMED
							|| second == ResolutionFeedbackResult.REOPENED ? 1 : 0);
			assertEquals(1, successfulResponses);
			assertTrue(first == ResolutionFeedbackResult.CONFIRMED
					|| first == ResolutionFeedbackResult.REOPENED
					|| first == ResolutionFeedbackResult.ALREADY_ANSWERED
					|| first == ResolutionFeedbackResult.NOT_CURRENTLY_RESOLVED);
			assertTrue(second == ResolutionFeedbackResult.CONFIRMED
					|| second == ResolutionFeedbackResult.REOPENED
					|| second == ResolutionFeedbackResult.ALREADY_ANSWERED
					|| second == ResolutionFeedbackResult.NOT_CURRENTLY_RESOLVED);
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void dashboardShowsPendingControlsAndPostUsesCsrfProtectedFlow() throws Exception {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);
		MockHttpSession session = authenticatedSession(fixture.student().getEmail(), "STUDENT");

		MvcResult dashboard = mockMvc.perform(get("/student/dashboard").session(session))
				.andExpect(status().isOk())
				.andReturn();
		String dashboardHtml = dashboard.getResponse().getContentAsString();
		assertTrue(dashboardHtml.contains("data-theme-toggle"));
		assertTrue(dashboardHtml.contains("Yes, resolved"));
		assertTrue(dashboardHtml.contains("No, not resolved"));
		CsrfToken csrfToken = (CsrfToken) dashboard.getRequest()
				.getAttribute(CsrfToken.class.getName());
		assertNotNull(csrfToken);

		MvcResult response = mockMvc.perform(post(
						"/student/complaints/{complaintId}/resolution-feedback/{feedbackId}",
						fixture.complaint().getId(), feedback.getId())
						.session(session)
						.param("response", "CONFIRMED")
						.param(csrfToken.getParameterName(), csrfToken.getToken()))
				.andExpect(status().is3xxRedirection())
				.andReturn();

		assertTrue(response.getFlashMap().get("resolutionFeedbackMessage").toString().contains("confirming"));
		assertEquals(ResolutionResponse.CONFIRMED,
				feedbackRepository.findById(feedback.getId()).orElseThrow().getResponse());
	}

	@Test
	void adminDetailsShowStudentResponseAndTimestamp() throws Exception {
		Fixture fixture = createFixture();
		ComplaintResolutionFeedback feedback = resolveAndGetFeedback(fixture);
		assertEquals(ResolutionFeedbackResult.CONFIRMED, respond(
				fixture, feedback, ResolutionResponse.CONFIRMED));
		ComplaintResolutionFeedback saved = feedbackRepository.findById(feedback.getId()).orElseThrow();

		String details = mockMvc.perform(get("/admin/complaints/{id}", fixture.complaint().getId())
						.session(authenticatedSession(fixture.admin().getEmail(), "ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertTrue(details.contains("Student resolution responses"));
		assertTrue(details.contains("CONFIRMED"));
		assertTrue(details.contains(saved.getRespondedAt().toString()));
		assertTrue(details.contains("data-theme-toggle"));
	}

	@Test
	void adminDashboardAndComplaintQueueRenderTheSharedThemeControl() throws Exception {
		MockHttpSession adminSession = authenticatedSession("theme-admin@example.edu", "ADMIN");

		mockMvc.perform(get("/admin/dashboard").session(adminSession))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("data-theme-toggle")));
		mockMvc.perform(get("/admin/complaints").session(adminSession))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("data-theme-toggle")));
	}

	private Fixture createFixture() {
		String unique = UUID.randomUUID().toString();
		User student = createUser("student-" + unique + "@example.edu", UserRole.STUDENT);
		User admin = createUser("admin-" + unique + "@example.edu", UserRole.ADMIN);
		Complaint complaint = new Complaint();
		complaint.setTitle("Resolution feedback test complaint");
		complaint.setDescription("Complaint for resolution confirmation integration tests.");
		complaint.setFinalCategory(ComplaintCategory.ACADEMIC);
		complaint.setStatus(ComplaintStatus.IN_PROGRESS);
		complaint.setSubmittedBy(student);
		complaint = complaintRepository.saveAndFlush(complaint);
		complaintIds.add(complaint.getId());

		ComplaintHistory initialHistory = new ComplaintHistory();
		initialHistory.setComplaint(complaint);
		initialHistory.setNewStatus(ComplaintStatus.IN_PROGRESS);
		initialHistory.setChangedBy(student);
		initialHistory.setRemarks("Initial test status.");
		historyRepository.saveAndFlush(initialHistory);
		return new Fixture(complaint, student, admin);
	}

	private User createUser(String email, UserRole role) {
		User user = new User();
		user.setName("Resolution Test User");
		user.setEmail(email);
		user.setPassword("test-password");
		user.setRole(role);
		User saved = userRepository.saveAndFlush(user);
		userIds.add(saved.getId());
		return saved;
	}

	private StatusUpdateResult resolve(Fixture fixture) {
		return complaintService.updateStatus(fixture.complaint().getId(), ComplaintStatus.RESOLVED,
				"Work completed.", fixture.admin().getEmail());
	}

	private ComplaintResolutionFeedback resolveAndGetFeedback(Fixture fixture) {
		assertEquals(StatusUpdateResult.UPDATED, resolve(fixture));
		return feedbackFor(fixture.complaint()).get(0);
	}

	private List<ComplaintResolutionFeedback> feedbackFor(Complaint complaint) {
		return feedbackRepository.findAllByComplaint_IdOrderByResolutionHistory_ChangedAtAsc(complaint.getId());
	}

	private ResolutionFeedbackResult respond(Fixture fixture, ComplaintResolutionFeedback feedback,
			ResolutionResponse response) {
		return complaintService.respondToResolutionFeedback(
				fixture.complaint().getId(), feedback.getId(), response, fixture.student().getEmail());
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

	private record Fixture(Complaint complaint, User student, User admin) {
	}
}
