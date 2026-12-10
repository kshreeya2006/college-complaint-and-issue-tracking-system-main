package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintService.SuggestionUpdateResult;
import com.collegecomplaint.system.service.classification.ClassificationSuggestion;
import com.collegecomplaint.system.service.classification.ComplaintClassifier;

class ComplaintSuggestionUpdateTest {

	@Test
	void automaticClassificationStoresSuggestionsWithoutChangingFinalDecisions() {
		ComplaintRepository complaintRepository = mock(ComplaintRepository.class);
		ComplaintHistoryRepository historyRepository = mock(ComplaintHistoryRepository.class);
		DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
		UserRepository userRepository = mock(UserRepository.class);
		ComplaintClassifier classifier = mock(ComplaintClassifier.class);
		Department suggestedDepartment = department(4L, "IT Support");
		when(userRepository.findByEmailIgnoreCase("student@example.edu")).thenReturn(Optional.of(new User()));
		when(classifier.classify("Wifi login failure", "Campus wifi is unavailable")).thenReturn(
				new ClassificationSuggestion(ComplaintCategory.IT, UrgencyLevel.MEDIUM, "IT Support"));
		when(departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc("IT Support"))
				.thenReturn(List.of(suggestedDepartment));
		when(complaintRepository.save(any(Complaint.class))).thenAnswer(invocation -> invocation.getArgument(0));
		ComplaintService service = new ComplaintService(complaintRepository, historyRepository, departmentRepository,
				userRepository, classifier);

		ComplaintForm form = new ComplaintForm();
		form.setTitle("Wifi login failure");
		form.setDescription("Campus wifi is unavailable");
		form.setCategory(ComplaintCategory.ACADEMIC);
		Complaint saved = service.submitComplaint(form, "student@example.edu");

		assertEquals(ComplaintCategory.ACADEMIC, saved.getFinalCategory());
		assertEquals(ComplaintCategory.IT, saved.getSuggestedCategory());
		assertEquals(UrgencyLevel.MEDIUM, saved.getSuggestedUrgency());
		assertEquals(suggestedDepartment, saved.getSuggestedDepartment());
		assertNull(saved.getFinalUrgency());
		assertNull(saved.getAssignedDepartment());
	}

	@Test
	void adminSuggestionCorrectionDoesNotChangeFinalDecisionsOrAssignment() {
		ComplaintRepository complaintRepository = mock(ComplaintRepository.class);
		ComplaintHistoryRepository historyRepository = mock(ComplaintHistoryRepository.class);
		DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
		UserRepository userRepository = mock(UserRepository.class);
		ComplaintClassifier classifier = mock(ComplaintClassifier.class);
		Complaint complaint = new Complaint();
		Department assignedDepartment = department(2L, "Academic Affairs");
		Department correctedDepartment = department(9L, "IT Support");
		complaint.setFinalCategory(ComplaintCategory.ACADEMIC);
		complaint.setFinalUrgency(UrgencyLevel.HIGH);
		complaint.setAssignedDepartment(assignedDepartment);
		when(complaintRepository.findById(12L)).thenReturn(Optional.of(complaint));
		when(departmentRepository.findById(9L)).thenReturn(Optional.of(correctedDepartment));
		ComplaintService service = new ComplaintService(complaintRepository, historyRepository, departmentRepository,
				userRepository, classifier);

		SuggestionUpdateResult result = service.updateSuggestions(12L, ComplaintCategory.IT, UrgencyLevel.LOW, 9L);

		assertEquals(SuggestionUpdateResult.UPDATED, result);
		assertEquals(ComplaintCategory.IT, complaint.getSuggestedCategory());
		assertEquals(UrgencyLevel.LOW, complaint.getSuggestedUrgency());
		assertEquals(correctedDepartment, complaint.getSuggestedDepartment());
		assertEquals(ComplaintCategory.ACADEMIC, complaint.getFinalCategory());
		assertEquals(UrgencyLevel.HIGH, complaint.getFinalUrgency());
		assertEquals(assignedDepartment, complaint.getAssignedDepartment());
		verify(complaintRepository).save(complaint);
	}

	private Department department(Long id, String name) {
		Department department = new Department();
		department.setId(id);
		department.setDepartmentName(name);
		return department;
	}
}