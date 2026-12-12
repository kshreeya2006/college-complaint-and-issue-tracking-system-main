package com.collegecomplaint.system.config;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.StudentDepartment;
import com.collegecomplaint.system.repository.DepartmentRepository;

@Component
public class InitialDepartmentProvisioner implements ApplicationRunner {

	private static final List<String> DEPARTMENT_NAMES = Stream.concat(
			List.of("Academic Affairs", "Maintenance", "Hostel Administration", "Accounts", "IT Support",
					"General Administration").stream(),
			StudentDepartment.names().stream()).collect(Collectors.toList());

	private final DepartmentRepository departmentRepository;

	public InitialDepartmentProvisioner(DepartmentRepository departmentRepository) {
		this.departmentRepository = departmentRepository;
	}

	@Override
	public void run(ApplicationArguments args) {
		for (String departmentName : DEPARTMENT_NAMES) {
			if (departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc(departmentName).isEmpty()) {
				Department department = new Department();
				department.setDepartmentName(departmentName);
				departmentRepository.save(department);
			}
		}
	}
}