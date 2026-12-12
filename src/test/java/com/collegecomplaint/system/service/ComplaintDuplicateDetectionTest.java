package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintService.SubmissionResult;
import com.collegecomplaint.system.service.classification.ClassificationSuggestion;
import com.collegecomplaint.system.service.classification.ComplaintClassifier;

class ComplaintDuplicateDetectionTest {

	private static final String STUDENT_EMAIL = "student@example.edu";

	@Test
	void exactTitleAndDescriptionAreReportedAsPotentialDuplicate() {
		assertPotentialDuplicate(form("Classroom projector issue", "The projector in room 12 is not working."),
				complaint("Classroom projector issue", "The projector in room 12 is not working.",
						ComplaintCategory.ACADEMIC, ComplaintStatus.SUBMITTED, 31L));
	}

	@Test
	void ignoresCaseDifferences() {
		assertPotentialDuplicate(form("CLASSROOM PROJECTOR ISSUE", "THE PROJECTOR IN ROOM 12 IS NOT WORKING."),
				complaint("Classroom projector issue", "The projector in room 12 is not working.",
						ComplaintCategory.ACADEMIC, ComplaintStatus.SUBMITTED, 32L));
	}

	@Test
	void collapsesLeadingTrailingAndRepeatedWhitespace() {
		assertPotentialDuplicate(form("  Classroom\t projector   issue  ",
						"\nThe projector   in room 12 is not working.  "),
				complaint("Classroom projector issue", "The projector in room 12 is not working.",
						ComplaintCategory.ACADEMIC, ComplaintStatus.ASSIGNED, 33L));
	}

	@Test
	void ignoresPunctuationDifferences() {
		assertPotentialDuplicate(form("Wi-Fi outage!", "Campus network isn't working.", ComplaintCategory.IT),
				complaint("WiFi outage", "Campus network isnt working",
						ComplaintCategory.IT, ComplaintStatus.IN_PROGRESS, 34L));
	}

	@Test
	void appliesUnicodeCompatibilityNormalization() {
		assertPotentialDuplicate(form("Ｃａｍｐｕｓ WiFi outage", "Cafe\u0301 network is unavailable.",
						ComplaintCategory.IT),
				complaint("Campus WiFi outage", "Café network is unavailable.",
						ComplaintCategory.IT, ComplaintStatus.SUBMITTED, 35L));
	}

	@Test
	void differentCategoryIsNotConsideredDuplicate() {
		Fixture fixture = new Fixture(complaint("Projector issue", "The room projector is broken.",
				ComplaintCategory.IT, ComplaintStatus.SUBMITTED, 36L));

		SubmissionResult result = fixture.service.submitComplaint(
				form("Projector issue", "The room projector is broken."), STUDENT_EMAIL, null);

		assertNotNull(result.complaint());
		assertNull(result.duplicateNotice());
	}

	@Test
	void differentDescriptionIsNotConsideredDuplicate() {
		Fixture fixture = new Fixture(complaint("Projector issue", "The projector is broken.",
				ComplaintCategory.ACADEMIC, ComplaintStatus.SUBMITTED, 37L));

		SubmissionResult result = fixture.service.submitComplaint(
				form("Projector issue", "The projector in room 12 is broken."), STUDENT_EMAIL, null);

		assertNotNull(result.complaint());
		assertNull(result.duplicateNotice());
	}

	@ParameterizedTest
	@EnumSource(value = ComplaintStatus.class, names = { "SUBMITTED", "ASSIGNED", "IN_PROGRESS" })
	void considersEveryActiveStatusForDuplicates(ComplaintStatus status) {
		assertPotentialDuplicate(form("Library access", "The study room door will not open.",
						ComplaintCategory.FACILITIES),
				complaint("Library access", "The study room door will not open.",
						ComplaintCategory.FACILITIES, status, 40L + status.ordinal()));
	}

	@ParameterizedTest
	@EnumSource(value = ComplaintStatus.class, names = { "RESOLVED", "REJECTED" })
	void resolvedAndRejectedComplaintsAreNotDuplicates(ComplaintStatus status) {
		Fixture fixture = new Fixture(complaint("Library access", "The study room door will not open.",
				ComplaintCategory.FACILITIES, status, 50L + status.ordinal()));

		SubmissionResult result = fixture.service.submitComplaint(
				form("Library access", "The study room door will not open.", ComplaintCategory.FACILITIES),
				STUDENT_EMAIL, null);

		assertNotNull(result.complaint());
		assertNull(result.duplicateNotice());
		assertNull(result.complaint().getDuplicateOf());
	}

	@Test
	void submitAnywayRechecksAndSavesTheMatchingDuplicateReference() {
		Complaint existing = complaint("Lab network", "The lab network is unavailable.",
				ComplaintCategory.IT, ComplaintStatus.SUBMITTED, 61L);
		Fixture fixture = new Fixture(existing);
		ComplaintForm form = form("Lab network", "The lab network is unavailable.", ComplaintCategory.IT);

		SubmissionResult warning = fixture.service.submitComplaint(form, STUDENT_EMAIL, null);
		assertNull(warning.complaint());
		assertEquals(61L, warning.duplicateNotice().complaintId());
		verify(fixture.complaintRepository, never()).save(any(Complaint.class));

		SubmissionResult submitted = fixture.service.submitComplaint(form, STUDENT_EMAIL, 61L);

		assertNotNull(submitted.complaint());
		assertEquals(existing, submitted.complaint().getDuplicateOf());
		assertNull(submitted.duplicateNotice());
		verify(fixture.complaintHistoryRepository).save(any(ComplaintHistory.class));
	}

	@Test
	void doesNotLinkAReportedDuplicateThatIsNoLongerActive() {
		Complaint existing = complaint("Lab network", "The lab network is unavailable.",
				ComplaintCategory.IT, ComplaintStatus.SUBMITTED, 62L);
		Fixture fixture = new Fixture(existing);
		ComplaintForm form = form("Lab network", "The lab network is unavailable.", ComplaintCategory.IT);

		SubmissionResult warning = fixture.service.submitComplaint(form, STUDENT_EMAIL, null);
		assertNotNull(warning.duplicateNotice());

		existing.setStatus(ComplaintStatus.RESOLVED);
		SubmissionResult submitted = fixture.service.submitComplaint(form, STUDENT_EMAIL, 62L);

		assertNotNull(submitted.complaint());
		assertNull(submitted.complaint().getDuplicateOf());
		assertTrue(submitted.previousDuplicateNoLongerActive());
		assertNull(submitted.duplicateNotice());
	}

	@Test
	void submitsNormallyAndRecordsInitialHistoryWhenNoDuplicateExists() {
		Fixture fixture = new Fixture(null);

		SubmissionResult result = fixture.service.submitComplaint(
				form("Broken chair", "A chair in the library needs repair."), STUDENT_EMAIL, null);

		assertNotNull(result.complaint());
		assertNull(result.duplicateNotice());
		assertFalse(result.previousDuplicateNoLongerActive());
		assertNull(result.complaint().getDuplicateOf());
		assertEquals(ComplaintStatus.SUBMITTED, result.complaint().getStatus());
		verify(fixture.complaintClassifier).classify(
				"Broken chair", "A chair in the library needs repair.");
		verify(fixture.complaintHistoryRepository).save(any(ComplaintHistory.class));
	}

	private void assertPotentialDuplicate(ComplaintForm form, Complaint existing) {
		Fixture fixture = new Fixture(existing);

		SubmissionResult result = fixture.service.submitComplaint(form, STUDENT_EMAIL, null);

		assertNull(result.complaint());
		assertNotNull(result.duplicateNotice());
		assertEquals(existing.getId(), result.duplicateNotice().complaintId());
		assertEquals(existing.getStatus(), result.duplicateNotice().status());
		verify(fixture.complaintRepository, never()).save(any(Complaint.class));
		verify(fixture.complaintClassifier, never()).classify(anyString(), anyString());
		verify(fixture.complaintHistoryRepository, never()).save(any(ComplaintHistory.class));
	}

	private static ComplaintForm form(String title, String description) {
		return form(title, description, ComplaintCategory.ACADEMIC);
	}

	private static ComplaintForm form(String title, String description, ComplaintCategory category) {
		ComplaintForm form = new ComplaintForm();
		form.setTitle(title);
		form.setDescription(description);
		form.setCategory(category);
		return form;
	}

	private static Complaint complaint(String title, String description, ComplaintCategory category,
			ComplaintStatus status, Long id) {
		Complaint complaint = new Complaint();
		complaint.setId(id);
		complaint.setTitle(title);
		complaint.setDescription(description);
		complaint.setFinalCategory(category);
		complaint.setStatus(status);
		return complaint;
	}

	private static class Fixture {
		private final ComplaintRepository complaintRepository = mock(ComplaintRepository.class);
		private final ComplaintHistoryRepository complaintHistoryRepository = mock(ComplaintHistoryRepository.class);
		private final DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
		private final UserRepository userRepository = mock(UserRepository.class);
		private final ComplaintClassifier complaintClassifier = mock(ComplaintClassifier.class);
		private final ComplaintService service;

		private Fixture(Complaint candidate) {
			User student = new User();
			student.setId(1L);
			student.setEmail(STUDENT_EMAIL);
			when(userRepository.findByEmailIgnoreCase(STUDENT_EMAIL)).thenReturn(Optional.of(student));
			when(complaintRepository.findAllByFinalCategoryAndStatusInOrderByIdAsc(
					org.mockito.ArgumentMatchers.any(ComplaintCategory.class), anyCollection()))
					.thenAnswer(invocation -> {
						ComplaintCategory category = invocation.getArgument(0);
						Collection<ComplaintStatus> statuses = invocation.getArgument(1);
						if (candidate != null && candidate.getFinalCategory() == category
								&& statuses.contains(candidate.getStatus())) {
							return List.of(candidate);
						}
						return List.of();
					});
			when(complaintClassifier.classify(anyString(), anyString())).thenReturn(
					new ClassificationSuggestion(ComplaintCategory.OTHER, UrgencyLevel.LOW,
							"General Administration"));
			Department department = new Department();
			department.setId(1L);
			department.setDepartmentName("General Administration");
			when(departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc("General Administration"))
					.thenReturn(List.of(department));
			when(complaintRepository.save(any(Complaint.class))).thenAnswer(invocation -> {
				Complaint saved = invocation.getArgument(0);
				if (saved.getId() == null) {
					saved.setId(100L);
				}
				return saved;
			});
			service = new ComplaintService(complaintRepository, complaintHistoryRepository, departmentRepository,
					userRepository, complaintClassifier);
		}
	}
}
