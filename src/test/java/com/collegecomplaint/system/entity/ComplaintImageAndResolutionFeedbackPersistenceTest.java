package com.collegecomplaint.system.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.repository.ComplaintImageRepository;
import com.collegecomplaint.system.repository.ComplaintResolutionFeedbackRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintImageStorageService;

@SpringBootTest
@Transactional
class ComplaintImageAndResolutionFeedbackPersistenceTest {

	@Autowired
	private ComplaintImageRepository complaintImageRepository;

	@Autowired
	private ComplaintResolutionFeedbackRepository feedbackRepository;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private ComplaintImageStorageService imageStorageService;

	@Test
	void storageFoundationUsesConfiguredDirectoryAndUuidFilenames() {
		assertEquals(java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "college-complaint-test-images")
				.toAbsolutePath().normalize(), imageStorageService.getStorageDirectory());

		String firstFilename = imageStorageService.generateStorageFilename();
		String secondFilename = imageStorageService.generateStorageFilename();
		assertEquals(36, UUID.fromString(firstFilename).toString().length());
		assertNotEquals(firstFilename, secondFilename);
		assertTrue(imageStorageService.getStorageDirectory().isAbsolute());
	}

	@Test
	void persistsImageMetadataAndLimitsComplaintToOneImage() {
		Complaint complaint = createComplaint("image-owner@example.edu");
		ComplaintImage image = new ComplaintImage();
		image.setComplaint(complaint);
		image.setStorageFilename(UUID.randomUUID().toString());
		image.setMediaType("image/png");
		image.setFileSize(2048);

		ComplaintImage saved = complaintImageRepository.saveAndFlush(image);
		Long imageId = saved.getId();
		assertNotNull(saved.getUploadedAt());

		entityManager.clear();
		ComplaintImage persisted = complaintImageRepository.findById(imageId).orElseThrow();
		assertEquals(complaint.getId(), persisted.getComplaint().getId());
		assertEquals("image/png", persisted.getMediaType());
		assertEquals(2048, persisted.getFileSize());
		assertEquals(36, persisted.getStorageFilename().length());

		ComplaintImage secondImage = new ComplaintImage();
		secondImage.setComplaint(complaint);
		secondImage.setStorageFilename(UUID.randomUUID().toString());
		secondImage.setMediaType("image/jpeg");
		secondImage.setFileSize(1024);
		assertThrows(DataIntegrityViolationException.class,
				() -> complaintImageRepository.saveAndFlush(secondImage));
	}

	@Test
	void supportsPendingAndCompletedFeedbackForSeparateResolutionCycles() {
		Complaint complaint = createComplaint("feedback-owner@example.edu");
		ComplaintHistory firstResolution = createResolutionHistory(complaint, ComplaintStatus.IN_PROGRESS);
		ComplaintHistory secondResolution = createResolutionHistory(complaint, ComplaintStatus.IN_PROGRESS);

		ComplaintResolutionFeedback pending = new ComplaintResolutionFeedback();
		pending.setComplaint(complaint);
		pending.setResolutionHistory(firstResolution);

		LocalDateTime responseTime = LocalDateTime.of(2026, 12, 11, 10, 0);
		ComplaintResolutionFeedback completed = new ComplaintResolutionFeedback();
		completed.setComplaint(complaint);
		completed.setResolutionHistory(secondResolution);
		completed.setResponse(ResolutionResponse.CONFIRMED);
		completed.setRespondedAt(responseTime);

		feedbackRepository.saveAndFlush(pending);
		feedbackRepository.saveAndFlush(completed);
		Long pendingId = pending.getId();
		Long completedId = completed.getId();
		entityManager.clear();

		ComplaintResolutionFeedback persistedPending = feedbackRepository.findById(pendingId).orElseThrow();
		ComplaintResolutionFeedback persistedCompleted = feedbackRepository.findById(completedId).orElseThrow();

		assertEquals(complaint.getId(), persistedPending.getComplaint().getId());
		assertNull(persistedPending.getResponse());
		assertNull(persistedPending.getRespondedAt());
		assertEquals(complaint.getId(), persistedCompleted.getComplaint().getId());
		assertEquals(secondResolution.getId(), persistedCompleted.getResolutionHistory().getId());
		assertEquals(ResolutionResponse.CONFIRMED, persistedCompleted.getResponse());
		assertEquals(responseTime, persistedCompleted.getRespondedAt());
		assertEquals(2, feedbackRepository
				.findAllByComplaint_IdOrderByResolutionHistory_ChangedAtAsc(complaint.getId()).size());
	}

	@Test
	void persistsNotResolvedResponseAndTimestamp() {
		Complaint complaint = createComplaint("feedback-reopen@example.edu");
		ComplaintHistory resolution = createResolutionHistory(complaint, ComplaintStatus.IN_PROGRESS);
		LocalDateTime responseTime = LocalDateTime.of(2026, 12, 11, 10, 5);
		ComplaintResolutionFeedback feedback = new ComplaintResolutionFeedback();
		feedback.setComplaint(complaint);
		feedback.setResolutionHistory(resolution);
		feedback.setResponse(ResolutionResponse.NOT_RESOLVED);
		feedback.setRespondedAt(responseTime);

		ComplaintResolutionFeedback persisted = feedbackRepository.saveAndFlush(feedback);

		assertEquals(ResolutionResponse.NOT_RESOLVED, persisted.getResponse());
		assertEquals(responseTime, persisted.getRespondedAt());
	}

	@Test
	void permitsOnlyOneFeedbackRecordPerResolutionHistoryEntry() {
		Complaint complaint = createComplaint("feedback-cycle@example.edu");
		ComplaintHistory resolution = createResolutionHistory(complaint, ComplaintStatus.IN_PROGRESS);

		ComplaintResolutionFeedback first = new ComplaintResolutionFeedback();
		first.setComplaint(complaint);
		first.setResolutionHistory(resolution);
		feedbackRepository.saveAndFlush(first);

		ComplaintResolutionFeedback duplicateCycle = new ComplaintResolutionFeedback();
		duplicateCycle.setComplaint(complaint);
		duplicateCycle.setResolutionHistory(resolution);
		assertThrows(DataIntegrityViolationException.class,
				() -> feedbackRepository.saveAndFlush(duplicateCycle));
	}

	private Complaint createComplaint(String email) {
		User student = new User();
		student.setName("Persistence Test Student");
		student.setEmail(email);
		student.setPassword("test-password");
		student.setRole(UserRole.STUDENT);
		userRepository.saveAndFlush(student);

		Complaint complaint = new Complaint();
		complaint.setTitle("Persistence test complaint");
		complaint.setDescription("A complaint for entity mapping tests.");
		complaint.setFinalCategory(ComplaintCategory.OTHER);
		complaint.setStatus(ComplaintStatus.RESOLVED);
		complaint.setSubmittedBy(student);
		return complaintRepository.saveAndFlush(complaint);
	}

	private ComplaintHistory createResolutionHistory(Complaint complaint, ComplaintStatus previousStatus) {
		ComplaintHistory history = new ComplaintHistory();
		history.setComplaint(complaint);
		history.setPreviousStatus(previousStatus);
		history.setNewStatus(ComplaintStatus.RESOLVED);
		history.setChangedAt(LocalDateTime.now());
		return entityManager.merge(history);
	}
}
