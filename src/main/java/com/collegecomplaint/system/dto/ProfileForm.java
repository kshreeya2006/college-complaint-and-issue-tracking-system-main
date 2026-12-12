package com.collegecomplaint.system.dto;

import com.collegecomplaint.system.entity.AcademicYear;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ProfileForm {

	@NotBlank(message = "Full name is required.")
	@Size(max = 100, message = "Full name must be 100 characters or fewer.")
	private String name;

	@NotBlank(message = "Email is required.")
	@Email(message = "Enter a valid email address.")
	@Size(max = 255, message = "Email must be 255 characters or fewer.")
	private String email;

	@Size(max = 50, message = "College roll number must be 50 characters or fewer.")
	private String rollNumber;

	private Long departmentId;

	private AcademicYear academicYear;

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public String getRollNumber() {
		return rollNumber;
	}

	public void setRollNumber(String rollNumber) {
		this.rollNumber = rollNumber;
	}

	public Long getDepartmentId() {
		return departmentId;
	}

	public void setDepartmentId(Long departmentId) {
		this.departmentId = departmentId;
	}

	public AcademicYear getAcademicYear() {
		return academicYear;
	}

	public void setAcademicYear(AcademicYear academicYear) {
		this.academicYear = academicYear;
	}
}
