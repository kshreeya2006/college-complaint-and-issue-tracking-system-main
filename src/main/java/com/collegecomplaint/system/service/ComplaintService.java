package com.collegecomplaint.system.service;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintImage;
import com.collegecomplaint.system.entity.ComplaintResolutionFeedback;
import com.collegecomplaint.system.entity.ResolutionResponse;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintImageRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.ComplaintResolutionFeedbackRepository;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.classification.ClassificationSuggestion;
import com.collegecomplaint.system.service.classification.ComplaintClassifier;

@Service
public class ComplaintService {

	private static final List<ComplaintStatus> PENDING_STATUSES = List.of(
			ComplaintStatus.SUBMITTED,
			ComplaintStatus.ASSIGNED,
			ComplaintStatus.IN_PROGRESS);

	private final ComplaintRepository complaintRepository;
	private final ComplaintHistoryRepository complaintHistoryRepository;
	private final DepartmentRepository departmentRepository;
	private final UserRepository userRepository;
	private final ComplaintClassifier complaintClassifier;
	private final ComplaintImageRepository complaintImageRepository;
	private final ComplaintImageStorageService complaintImageStorageService;
	private final ComplaintResolutionFeedbackRepository complaintResolutionFeedbackRepository;

	@Autowired
	public ComplaintService(ComplaintRepository complaintRepository,
			ComplaintHistoryRepository complaintHistoryRepository, DepartmentRepository departmentRepository,
			UserRepository userRepository, ComplaintClassifier complaintClassifier,
			ComplaintImageRepository complaintImageRepository,
			ComplaintImageStorageService complaintImageStorageService,
			ComplaintResolutionFeedbackRepository complaintResolutionFeedbackRepository) {
		this.complaintRepository = complaintRepository;
		this.complaintHistoryRepository = complaintHistoryRepository;
		this.departmentRepository = departmentRepository;
		this.userRepository = userRepository;
		this.complaintClassifier = complaintClassifier;
		this.complaintImageRepository = complaintImageRepository;
		this.complaintImageStorageService = complaintImageStorageService;
		this.complaintResolutionFeedbackRepository = complaintResolutionFeedbackRepository;
	}

	public ComplaintService(ComplaintRepository complaintRepository,
			ComplaintHistoryRepository complaintHistoryRepository, DepartmentRepository departmentRepository,
			UserRepository userRepository, ComplaintClassifier complaintClassifier,
			ComplaintImageRepository complaintImageRepository,
			ComplaintImageStorageService complaintImageStorageService) {
		this(complaintRepository, complaintHistoryRepository, departmentRepository, userRepository,
				complaintClassifier, complaintImageRepository, complaintImageStorageService, null);
	}

	public ComplaintService(ComplaintRepository complaintRepository,
			ComplaintHistoryRepository complaintHistoryRepository, DepartmentRepository departmentRepository,
			UserRepository userRepository, ComplaintClassifier complaintClassifier) {
		this(complaintRepository, complaintHistoryRepository, departmentRepository, userRepository,
				complaintClassifier, null, null, null);
	}

	@Transactional
	public Complaint submitComplaint(ComplaintForm form, String authenticatedEmail) {
		SubmissionResult result = submitComplaint(form, authenticatedEmail, null);
		if (result.complaint() == null) {
			throw new IllegalStateException("A potential duplicate was found and requires confirmation.");
		}
		return result.complaint();
	}

	@Transactional
	public SubmissionResult submitComplaint(ComplaintForm form, String authenticatedEmail,
			Long confirmedDuplicateId) {
		return submitComplaint(form, authenticatedEmail, confirmedDuplicateId, null);
	}

	@Transactional
	public SubmissionResult submitComplaint(ComplaintForm form, String authenticatedEmail,
			Long confirmedDuplicateId, String stagedImageToken) {
		User student = findAuthenticatedUser(authenticatedEmail);
		if (stagedImageToken != null && !stagedImageToken.isBlank()) {
			requireImageStorageService().assertStaged(stagedImageToken, student.getId());
		}
		List<Complaint> matchingDuplicates = findMatchingDuplicates(form);
		Complaint duplicate = matchingDuplicates.stream()
				.filter(candidate -> confirmedDuplicateId != null
						&& confirmedDuplicateId.equals(candidate.getId()))
				.findFirst()
				.orElse(null);

		if (duplicate == null && !matchingDuplicates.isEmpty()) {
			Complaint firstMatch = matchingDuplicates.get(0);
			return new SubmissionResult(null,
					new DuplicateNotice(firstMatch.getId(), firstMatch.getStatus()), false);
		}

		boolean previousDuplicateNoLongerActive = confirmedDuplicateId != null && duplicate == null;
		Complaint complaint = new Complaint();
		complaint.setTitle(form.getTitle().trim());
		complaint.setDescription(form.getDescription().trim());
		complaint.setFinalCategory(form.getCategory());
		ClassificationSuggestion suggestion = complaintClassifier.classify(complaint.getTitle(), complaint.getDescription());
		complaint.setSuggestedCategory(suggestion.category());
		complaint.setSuggestedUrgency(suggestion.urgency());
		complaint.setSuggestedDepartment(findDepartment(suggestion.departmentName()));
		complaint.setStatus(ComplaintStatus.SUBMITTED);
		complaint.setSubmittedBy(student);
		complaint.setDuplicateOf(duplicate);

		Complaint savedComplaint = complaintRepository.save(complaint);

		ComplaintHistory initialHistory = new ComplaintHistory();
		initialHistory.setComplaint(savedComplaint);
		initialHistory.setPreviousStatus(null);
		initialHistory.setNewStatus(ComplaintStatus.SUBMITTED);
		initialHistory.setChangedBy(student);
		complaintHistoryRepository.save(initialHistory);

		if (stagedImageToken != null && !stagedImageToken.isBlank()) {
			saveStagedComplaintImage(savedComplaint, student.getId(), stagedImageToken);
		}

		return new SubmissionResult(savedComplaint, null, previousDuplicateNoLongerActive);
	}

	@Transactional(readOnly = true)
	public String stageComplaintImage(MultipartFile image, String authenticatedEmail) {
		User student = findAuthenticatedUser(authenticatedEmail);
		return requireImageStorageService().stage(image, student.getId());
	}

	@Transactional(readOnly = true)
	public void discardStagedComplaintImage(String token, String authenticatedEmail) {
		if (token == null || token.isBlank()) {
			return;
		}
		User student = findAuthenticatedUser(authenticatedEmail);
		requireImageStorageService().discardStaged(token, student.getId());
	}

	@Transactional(readOnly = true)
	public boolean hasComplaintImage(Long complaintId) {
		return requireImageRepository().existsByComplaint_Id(complaintId);
	}

	@Transactional(readOnly = true)
	public StudentDashboard getStudentDashboard(String authenticatedEmail) {
		User student = findAuthenticatedUser(authenticatedEmail);
		Long studentId = student.getId();

		return new StudentDashboard(
				complaintRepository.countBySubmittedById(studentId),
				complaintRepository.countBySubmittedByIdAndStatusIn(studentId, PENDING_STATUSES),
				complaintRepository.countBySubmittedByIdAndStatus(studentId, ComplaintStatus.RESOLVED),
				complaintRepository.findAllBySubmittedByIdOrderByCreatedAtDesc(studentId),
				findPendingResolutionFeedbackIds(studentId));
	}

	@Transactional(readOnly = true)
	public Optional<ComplaintDetails> findStudentComplaint(Long complaintId, String authenticatedEmail) {
		User student = findAuthenticatedUser(authenticatedEmail);
		return complaintRepository.findByIdAndSubmittedById(complaintId, student.getId())
				.map(this::loadDetails);
	}

	@Transactional(readOnly = true)
	public AdminDashboard getAdminDashboard() {
		return new AdminDashboard(
				complaintRepository.count(),
				complaintRepository.countByStatus(ComplaintStatus.SUBMITTED),
				complaintRepository.countByStatus(ComplaintStatus.IN_PROGRESS),
				complaintRepository.countByStatus(ComplaintStatus.RESOLVED));
	}

	@Transactional(readOnly = true)
	public List<Complaint> findAllComplaints() {
		return complaintRepository.findAllByOrderByCreatedAtDesc();
	}

	@Transactional(readOnly = true)
	public Optional<ComplaintDetails> findAdminComplaint(Long complaintId) {
		return complaintRepository.findById(complaintId).map(this::loadDetails);
	}

	@Transactional(readOnly = true)
	public List<ComplaintResolutionFeedback> findResolutionFeedback(Long complaintId) {
		return requireResolutionFeedbackRepository()
				.findAllByComplaint_IdOrderByResolutionHistory_ChangedAtAsc(complaintId);
	}

	@Transactional(readOnly = true)
	public List<Department> findAllDepartments() {
		return departmentRepository.findAllByOrderByDepartmentNameAsc();
	}

	@Transactional
	public SuggestionUpdateResult updateSuggestions(Long complaintId, ComplaintCategory category,
			UrgencyLevel urgency, Long departmentId) {
		Optional<Complaint> complaintResult = complaintRepository.findById(complaintId);
		if (complaintResult.isEmpty()) {
			return SuggestionUpdateResult.NOT_FOUND;
		}

		Optional<Department> departmentResult = departmentRepository.findById(departmentId);
		if (departmentResult.isEmpty()) {
			return SuggestionUpdateResult.INVALID_DEPARTMENT;
		}

		Complaint complaint = complaintResult.get();
		complaint.setSuggestedCategory(category);
		complaint.setSuggestedUrgency(urgency);
		complaint.setSuggestedDepartment(departmentResult.get());
		complaintRepository.save(complaint);
		return SuggestionUpdateResult.UPDATED;
	}

	@Transactional
	public StatusUpdateResult updateStatus(Long complaintId, ComplaintStatus newStatus,
			String remarks, String authenticatedEmail) {
		User admin = findAuthenticatedUser(authenticatedEmail);
		Optional<Complaint> complaintResult = complaintRepository.findByIdForUpdate(complaintId);
		if (complaintResult.isEmpty()) {
			return StatusUpdateResult.NOT_FOUND;
		}

		Complaint complaint = complaintResult.get();
		ComplaintStatus previousStatus = complaint.getStatus();
		if (previousStatus == newStatus) {
			return StatusUpdateResult.UNCHANGED;
		}

		complaint.setStatus(newStatus);
		complaintRepository.save(complaint);

		ComplaintHistory history = new ComplaintHistory();
		history.setComplaint(complaint);
		history.setPreviousStatus(previousStatus);
		history.setNewStatus(newStatus);
		history.setChangedBy(admin);
		history.setRemarks(remarks == null || remarks.isBlank() ? null : remarks.trim());
		ComplaintHistory savedHistory = complaintHistoryRepository.saveAndFlush(history);

		if (newStatus == ComplaintStatus.RESOLVED) {
			ComplaintResolutionFeedback feedback = new ComplaintResolutionFeedback();
			feedback.setComplaint(complaint);
			feedback.setResolutionHistory(savedHistory);
			requireResolutionFeedbackRepository().saveAndFlush(feedback);
		}

		return StatusUpdateResult.UPDATED;
	}

	@Transactional
	public ResolutionFeedbackResult respondToResolutionFeedback(Long complaintId, Long feedbackId,
			ResolutionResponse response, String authenticatedEmail) {
		if (response == null) {
			return ResolutionFeedbackResult.INVALID_RESPONSE;
		}

		Optional<Complaint> complaintResult = complaintRepository.findByIdForUpdate(complaintId);
		if (complaintResult.isEmpty()) {
			return ResolutionFeedbackResult.NOT_FOUND;
		}

		Complaint complaint = complaintResult.get();
		User student = findAuthenticatedUser(authenticatedEmail);
		if (!complaint.getSubmittedBy().getId().equals(student.getId())) {
			return ResolutionFeedbackResult.NOT_OWNER;
		}
		if (complaint.getStatus() != ComplaintStatus.RESOLVED) {
			return ResolutionFeedbackResult.NOT_CURRENTLY_RESOLVED;
		}

		Optional<ComplaintHistory> currentResolution = complaintHistoryRepository
				.findFirstByComplaint_IdAndNewStatusOrderByIdDesc(
						complaintId, ComplaintStatus.RESOLVED);
		if (currentResolution.isEmpty()) {
			return ResolutionFeedbackResult.FEEDBACK_NOT_CURRENT;
		}

		Optional<ComplaintResolutionFeedback> feedbackResult = requireResolutionFeedbackRepository()
				.findByResolutionHistory_Id(currentResolution.get().getId());
		if (feedbackResult.isEmpty()) {
			return ResolutionFeedbackResult.FEEDBACK_NOT_CURRENT;
		}

		ComplaintResolutionFeedback feedback = feedbackResult.get();
		if (!feedback.getId().equals(feedbackId)
				|| !feedback.getComplaint().getId().equals(complaintId)) {
			return ResolutionFeedbackResult.FEEDBACK_NOT_CURRENT;
		}
		if (feedback.getResponse() != null || feedback.getRespondedAt() != null) {
			return ResolutionFeedbackResult.ALREADY_ANSWERED;
		}

		feedback.setResponse(response);
		feedback.setRespondedAt(LocalDateTime.now());
		requireResolutionFeedbackRepository().saveAndFlush(feedback);

		if (response == ResolutionResponse.NOT_RESOLVED) {
			complaint.setStatus(ComplaintStatus.IN_PROGRESS);
			complaintRepository.save(complaint);

			ComplaintHistory reopeningHistory = new ComplaintHistory();
			reopeningHistory.setComplaint(complaint);
			reopeningHistory.setPreviousStatus(ComplaintStatus.RESOLVED);
			reopeningHistory.setNewStatus(ComplaintStatus.IN_PROGRESS);
			reopeningHistory.setChangedBy(student);
			reopeningHistory.setRemarks("Student reported that the issue was not resolved.");
			complaintHistoryRepository.save(reopeningHistory);
			return ResolutionFeedbackResult.REOPENED;
		}

		return ResolutionFeedbackResult.CONFIRMED;
	}

	private ComplaintDetails loadDetails(Complaint complaint) {
		return new ComplaintDetails(complaint,
				complaintHistoryRepository.findByComplaint_IdOrderByChangedAtAsc(complaint.getId()));
	}

	private void saveStagedComplaintImage(Complaint complaint, Long studentId, String token) {
		ComplaintImageStorageService storageService = requireImageStorageService();
		ComplaintImageStorageService.StoredImage storedImage = storageService.consumeAndStore(token, studentId);
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status != TransactionSynchronization.STATUS_COMMITTED) {
						storageService.deleteStoredFile(storedImage);
					}
				}
			});
		}

		ComplaintImage image = new ComplaintImage();
		image.setComplaint(complaint);
		image.setStorageFilename(storedImage.storageFilename());
		image.setMediaType(storedImage.mediaType());
		image.setFileSize(storedImage.fileSize());
		try {
			requireImageRepository().saveAndFlush(image);
		} catch (RuntimeException exception) {
			storageService.deleteStoredFile(storedImage);
			throw exception;
		}
	}

	private ComplaintImageStorageService requireImageStorageService() {
		if (complaintImageStorageService == null) {
			throw new IllegalStateException("Complaint image storage is not configured.");
		}
		return complaintImageStorageService;
	}

	private ComplaintImageRepository requireImageRepository() {
		if (complaintImageRepository == null) {
			throw new IllegalStateException("Complaint image persistence is not configured.");
		}
		return complaintImageRepository;
	}

	private ComplaintResolutionFeedbackRepository requireResolutionFeedbackRepository() {
		if (complaintResolutionFeedbackRepository == null) {
			throw new IllegalStateException("Complaint resolution feedback is not configured.");
		}
		return complaintResolutionFeedbackRepository;
	}

	private Map<Long, Long> findPendingResolutionFeedbackIds(Long studentId) {
		Map<Long, Long> pendingFeedbackIds = new HashMap<>();
		Set<Long> handledComplaintIds = new HashSet<>();
		for (ComplaintResolutionFeedback feedback : requireResolutionFeedbackRepository()
				.findForStudentComplaintsInStatus(studentId, ComplaintStatus.RESOLVED)) {
			Long currentComplaintId = feedback.getComplaint().getId();
			if (handledComplaintIds.add(currentComplaintId)
					&& feedback.getResponse() == null && feedback.getRespondedAt() == null) {
				pendingFeedbackIds.put(currentComplaintId, feedback.getId());
			}
		}
		return Map.copyOf(pendingFeedbackIds);
	}

	private List<Complaint> findMatchingDuplicates(ComplaintForm form) {
		String normalizedTitle = normalizeComplaintText(form.getTitle());
		String normalizedDescription = normalizeComplaintText(form.getDescription());
		return complaintRepository.findAllByFinalCategoryAndStatusInOrderByIdAsc(
						form.getCategory(), PENDING_STATUSES)
				.stream()
				.filter(candidate -> normalizeComplaintText(candidate.getTitle()).equals(normalizedTitle))
				.filter(candidate -> normalizeComplaintText(candidate.getDescription())
						.equals(normalizedDescription))
				.toList();
	}

	private static String normalizeComplaintText(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFKC)
				.toLowerCase(Locale.ROOT)
				.replaceAll("\\p{P}+", "")
				.replaceAll("(?U)\\s+", " ")
				.trim();
	}

	private Department findDepartment(String departmentName) {
		return departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc(departmentName).stream()
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("The suggested department is not configured: " + departmentName));
	}

	private User findAuthenticatedUser(String authenticatedEmail) {
		return userRepository.findByEmailIgnoreCase(UserService.normalizeEmail(authenticatedEmail))
				.orElseThrow(() -> new IllegalStateException("The authenticated account could not be found."));
	}

	public record StudentDashboard(long total, long pending, long resolved, List<Complaint> complaints,
			Map<Long, Long> pendingResolutionFeedbackIds) {
	}

	public record AdminDashboard(long total, long submitted, long inProgress, long resolved) {
	}

	public record ComplaintDetails(Complaint complaint, List<ComplaintHistory> history) {
	}

	public record DuplicateNotice(Long complaintId, ComplaintStatus status) {
	}

	public record SubmissionResult(Complaint complaint, DuplicateNotice duplicateNotice,
			boolean previousDuplicateNoLongerActive) {
	}

	public enum StatusUpdateResult {
		UPDATED,
		UNCHANGED,
		NOT_FOUND
	}

	public enum SuggestionUpdateResult {
		UPDATED,
		INVALID_DEPARTMENT,
		NOT_FOUND
	}

	public enum ResolutionFeedbackResult {
		CONFIRMED,
		REOPENED,
		NOT_FOUND,
		NOT_OWNER,
		NOT_CURRENTLY_RESOLVED,
		ALREADY_ANSWERED,
		FEEDBACK_NOT_CURRENT,
		INVALID_RESPONSE
	}
}
