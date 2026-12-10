package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintService.SuggestionUpdateResult;

@SpringBootTest
@Transactional
class ComplaintClassificationIntegrationTest {

	@Autowired
	private ComplaintService complaintService;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private DepartmentRepository departmentRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private EntityManager entityManager;

	@Test
	void newComplaintPersistsSuggestionsAndAdminCorrectionsPreserveFinalDecisions() {
		User student = new User();
		student.setName("Phase Four Test Student");
		student.setEmail("phase4-integration@example.edu");
		student.setPassword("test-password");
		student.setRole(UserRole.STUDENT);
		userRepository.saveAndFlush(student);

		ComplaintForm form = new ComplaintForm();
		form.setTitle("Payment issue with campus services");
		form.setDescription("The student portal login and campus network outage means students cannot access course tools.");
		form.setCategory(ComplaintCategory.FINANCE);

		Complaint submitted = complaintService.submitComplaint(form, student.getEmail());
		entityManager.flush();
		entityManager.clear();

		Complaint persisted = complaintRepository.findById(submitted.getId()).orElseThrow();
		assertEquals(ComplaintCategory.FINANCE, persisted.getFinalCategory());
		assertEquals(ComplaintCategory.IT, persisted.getSuggestedCategory());
		assertEquals(UrgencyLevel.MEDIUM, persisted.getSuggestedUrgency());
		assertEquals("IT Support", persisted.getSuggestedDepartment().getDepartmentName());
		assertNull(persisted.getFinalUrgency());
		assertNull(persisted.getAssignedDepartment());

		Department assignedDepartment = findDepartment("Academic Affairs");
		Department correctedDepartment = findDepartment("Accounts");
		persisted.setFinalUrgency(UrgencyLevel.HIGH);
		persisted.setAssignedDepartment(assignedDepartment);
		complaintRepository.saveAndFlush(persisted);

		SuggestionUpdateResult result = complaintService.updateSuggestions(persisted.getId(),
				ComplaintCategory.FINANCE, UrgencyLevel.LOW, correctedDepartment.getId());
		assertEquals(SuggestionUpdateResult.UPDATED, result);
		entityManager.flush();
		entityManager.clear();

		Complaint corrected = complaintRepository.findById(submitted.getId()).orElseThrow();
		assertEquals(ComplaintCategory.FINANCE, corrected.getSuggestedCategory());
		assertEquals(UrgencyLevel.LOW, corrected.getSuggestedUrgency());
		assertEquals("Accounts", corrected.getSuggestedDepartment().getDepartmentName());
		assertEquals(ComplaintCategory.FINANCE, corrected.getFinalCategory());
		assertEquals(UrgencyLevel.HIGH, corrected.getFinalUrgency());
		assertEquals("Academic Affairs", corrected.getAssignedDepartment().getDepartmentName());
	}

	private Department findDepartment(String departmentName) {
		return departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc(departmentName).get(0);
	}
}