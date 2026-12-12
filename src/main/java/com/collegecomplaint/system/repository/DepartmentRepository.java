package com.collegecomplaint.system.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

import com.collegecomplaint.system.entity.Department;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

	List<Department> findAllByDepartmentNameIgnoreCaseOrderByIdAsc(String departmentName);

	List<Department> findAllByOrderByDepartmentNameAsc();

	List<Department> findAllByDepartmentNameInOrderByDepartmentNameAsc(Collection<String> departmentNames);
}
