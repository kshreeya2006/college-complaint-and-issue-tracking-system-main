package com.collegecomplaint.system.dto;

import com.collegecomplaint.system.entity.AcademicYear;
import com.collegecomplaint.system.entity.UserRole;

public record ProfileView(
		String name,
		String email,
		String rollNumber,
		Long departmentId,
		String departmentName,
		AcademicYear academicYear,
		UserRole role,
		boolean profileComplete) {
}
