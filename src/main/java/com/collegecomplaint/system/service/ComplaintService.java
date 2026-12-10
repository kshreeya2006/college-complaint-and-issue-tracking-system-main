package com.collegecomplaint.system.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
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

	public ComplaintService(ComplaintRepository complaintRepository,
			ComplaintHistoryRepository complaintHistoryRepository, DepartmentRepository departmentRepository,
			UserRepository userRepository, ComplaintClassifier complaintClassifier) {
		this.complaintRepository = complaintRepository;
		this.complaintHistoryRepository = complaintHistoryRepository;
		this.departmentRepository = departmentRepository;
		this.userRepository = userRepository;
		this.complaintClassifier = complaintClassifier;
	}

	@Transactional
	public Complaint submitComplaint(ComplaintForm form, String authenticatedEmail) {
		User student = findAuthenticatedUser(authenticatedEmail);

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

		Complaint savedComplaint = complaintRepository.save(complaint);

		ComplaintHistory initialHistory = new ComplaintHistory();
		initialHistory.setComplaint(savedComplaint);
		initialHistory.setPreviousStatus(null);
		initialHistory.setNewStatus(ComplaintStatus.SUBMITTED);
		initialHistory.setChangedBy(student);
		complaintHistoryRepository.save(initialHistory);

		return savedComplaint;
	}

	@Transactional(readOnly = true)
	public StudentDashboard getStudentDashboard(String authenticatedEmail) {
		User student = findAuthenticatedUser(authenticatedEmail);
		Long studentId = student.getId();

		return new StudentDashboard(
				complaintRepository.countBySubmittedById(studentId),
				complaintRepository.countBySubmittedByIdAndStatusIn(studentId, PENDING_STATUSES),
				complaintRepository.countBySubmittedByIdAndStatus(studentId, ComplaintStatus.RESOLVED),
				complaintRepository.findAllBySubmittedByIdOrderByCreatedAtDesc(studentId));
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
		Optional<Complaint> complaintResult = complaintRepository.findById(complaintId);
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
		complaintHistoryRepository.save(history);

		return StatusUpdateResult.UPDATED;
	}

	private ComplaintDetails loadDetails(Complaint complaint) {
		return new ComplaintDetails(complaint,
				complaintHistoryRepository.findByComplaint_IdOrderByChangedAtAsc(complaint.getId()));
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

	public record StudentDashboard(long total, long pending, long resolved, List<Complaint> complaints) {
	}

	public record AdminDashboard(long total, long submitted, long inProgress, long resolved) {
	}

	public record ComplaintDetails(Complaint complaint, List<ComplaintHistory> history) {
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
}
