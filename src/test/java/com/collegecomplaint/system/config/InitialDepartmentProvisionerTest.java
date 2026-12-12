package com.collegecomplaint.system.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.StudentDepartment;
import com.collegecomplaint.system.repository.DepartmentRepository;

class InitialDepartmentProvisionerTest {

	@Test
	void reusesExistingDepartmentNamesInsteadOfCreatingDuplicates() {
		DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
		when(departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc(anyString())).thenAnswer(invocation -> {
			String requestedName = invocation.getArgument(0);
			if ("Academic Affairs".equals(requestedName)) {
				return List.of(department(1L, requestedName), department(7L, requestedName));
			}
			return List.of();
		});
		InitialDepartmentProvisioner provisioner = new InitialDepartmentProvisioner(departmentRepository);

		provisioner.run(null);

		ArgumentCaptor<Department> savedDepartments = ArgumentCaptor.forClass(Department.class);
		verify(departmentRepository, times(StudentDepartment.values().length + 5))
				.save(savedDepartments.capture());
		Set<String> savedNames = savedDepartments.getAllValues().stream()
				.map(Department::getDepartmentName)
				.collect(Collectors.toSet());
		assertEquals(StudentDepartment.values().length + 5, savedNames.size());
		assertTrue(savedNames.containsAll(StudentDepartment.names()));
		assertFalse(savedNames.contains("Academic Affairs"));
	}

	private Department department(Long id, String name) {
		Department department = new Department();
		department.setId(id);
		department.setDepartmentName(name);
		return department;
	}
}