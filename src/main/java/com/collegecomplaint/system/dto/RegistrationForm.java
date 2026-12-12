package com.collegecomplaint.system.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.collegecomplaint.system.entity.AcademicYear;

public class RegistrationForm {

	@NotBlank(message = "Full name is required.")
	@Size(max = 100, message = "Full name must be 100 characters or fewer.")
	private String name;

	@NotBlank(message = "Email is required.")
	@Email(message = "Enter a valid email address.")
	@Size(max = 255, message = "Email must be 255 characters or fewer.")
	private String email;

	@NotBlank(message = "College roll number is required.")
	@Size(max = 50, message = "College roll number must be 50 characters or fewer.")
	private String rollNumber;

	@NotNull(message = "Select your department.")
	private Long departmentId;

	@NotNull(message = "Select your academic year.")
	private AcademicYear academicYear;

	@NotBlank(message = "Password is required.")
	@Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters.")
	private String password;

	@NotBlank(message = "Please confirm your password.")
	private String confirmPassword;

	@AssertTrue(message = "Passwords do not match.")
	public boolean isPasswordsMatch() {
		return password != null && password.equals(confirmPassword);
	}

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

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getConfirmPassword() {
		return confirmPassword;
	}

	public void setConfirmPassword(String confirmPassword) {
		this.confirmPassword = confirmPassword;
	}
}
