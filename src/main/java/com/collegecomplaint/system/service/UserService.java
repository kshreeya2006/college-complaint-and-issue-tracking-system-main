package com.collegecomplaint.system.service;

import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.entity.AcademicYear;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;

@Service
public class UserService {

	private final UserRepository userRepository;
	private final DepartmentRepository departmentRepository;
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, DepartmentRepository departmentRepository,
			PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.departmentRepository = departmentRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public RegistrationResult registerStudent(String name, String email, String rollNumber, Long departmentId,
			AcademicYear academicYear, String rawPassword) {
		String normalizedEmail = normalizeEmail(email);
		String normalizedRollNumber = normalizeRollNumber(rollNumber);
		if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
			return RegistrationResult.EMAIL_ALREADY_EXISTS;
		}
		if (userRepository.existsByRollNumberIgnoreCase(normalizedRollNumber)) {
			return RegistrationResult.ROLL_NUMBER_ALREADY_EXISTS;
		}

		Optional<Department> department = departmentRepository.findById(departmentId);
		if (department.isEmpty()) {
			return RegistrationResult.DEPARTMENT_NOT_FOUND;
		}

		User user = new User();
		user.setName(name.trim());
		user.setEmail(normalizedEmail);
		user.setRollNumber(normalizedRollNumber);
		user.setPassword(passwordEncoder.encode(rawPassword));
		user.setRole(UserRole.STUDENT);
		user.setDepartment(department.get());
		user.setAcademicYear(academicYear);
		userRepository.save(user);
		return RegistrationResult.REGISTERED;
	}

	public static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	public static String normalizeRollNumber(String rollNumber) {
		return rollNumber.trim().toUpperCase(Locale.ROOT);
	}

	public enum RegistrationResult {
		REGISTERED,
		EMAIL_ALREADY_EXISTS,
		ROLL_NUMBER_ALREADY_EXISTS,
		DEPARTMENT_NOT_FOUND
	}
}
