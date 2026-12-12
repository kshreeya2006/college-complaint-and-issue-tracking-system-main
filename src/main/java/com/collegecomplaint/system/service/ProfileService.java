package com.collegecomplaint.system.service;

import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.dto.ProfileForm;
import com.collegecomplaint.system.dto.ProfileView;
import com.collegecomplaint.system.dto.SidebarProfile;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;

@Service
public class ProfileService {

	private final UserRepository userRepository;
	private final DepartmentRepository departmentRepository;

	public ProfileService(UserRepository userRepository, DepartmentRepository departmentRepository) {
		this.userRepository = userRepository;
		this.departmentRepository = departmentRepository;
	}

	@Transactional(readOnly = true)
	public ProfileView getProfile(String authenticatedEmail) {
		return toProfileView(findCurrentUser(authenticatedEmail));
	}

	@Transactional(readOnly = true)
	public Optional<SidebarProfile> getSidebarProfile(String authenticatedEmail) {
		Optional<User> account = userRepository.findByEmailIgnoreCase(UserService.normalizeEmail(authenticatedEmail));
		if (account.isEmpty()) {
			return Optional.empty();
		}
		User user = account.get();
		String displayName = user.getName() == null || user.getName().isBlank()
				? user.getEmail()
				: user.getName().trim();
		String roleLabel = switch (user.getRole()) {
			case STUDENT -> "Student";
			case ADMIN -> "Administrator";
			case DEPARTMENT_STAFF -> "Department staff";
		};
		return Optional.of(new SidebarProfile(displayName, roleLabel, initials(displayName), isProfileComplete(user)));
	}

	@Transactional
	public ProfileUpdateResult updateProfile(String authenticatedEmail, ProfileForm form) {
		User user = findCurrentUser(authenticatedEmail);
		String normalizedEmail = UserService.normalizeEmail(form.getEmail());
		if (userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, user.getId())) {
			return ProfileUpdateResult.EMAIL_ALREADY_EXISTS;
		}

		if (user.getRole() == UserRole.STUDENT) {
			ProfileUpdateResult studentFieldsResult = updateStudentFields(user, form);
			if (studentFieldsResult != ProfileUpdateResult.UPDATED) {
				return studentFieldsResult;
			}
		}

		user.setName(form.getName().trim());
		user.setEmail(normalizedEmail);
		userRepository.saveAndFlush(user);
		return ProfileUpdateResult.UPDATED;
	}

	private ProfileUpdateResult updateStudentFields(User user, ProfileForm form) {
		if (form.getRollNumber() == null || form.getRollNumber().isBlank()) {
			return ProfileUpdateResult.ROLL_NUMBER_REQUIRED;
		}
		String normalizedRollNumber = UserService.normalizeRollNumber(form.getRollNumber());
		if (userRepository.existsByRollNumberIgnoreCaseAndIdNot(normalizedRollNumber, user.getId())) {
			return ProfileUpdateResult.ROLL_NUMBER_ALREADY_EXISTS;
		}
		if (form.getDepartmentId() == null) {
			return ProfileUpdateResult.DEPARTMENT_REQUIRED;
		}
		Optional<Department> department = departmentRepository.findById(form.getDepartmentId());
		if (department.isEmpty()) {
			return ProfileUpdateResult.DEPARTMENT_NOT_FOUND;
		}
		if (form.getAcademicYear() == null) {
			return ProfileUpdateResult.ACADEMIC_YEAR_REQUIRED;
		}

		user.setRollNumber(normalizedRollNumber);
		user.setDepartment(department.get());
		user.setAcademicYear(form.getAcademicYear());
		return ProfileUpdateResult.UPDATED;
	}

	private User findCurrentUser(String authenticatedEmail) {
		return userRepository.findByEmailIgnoreCase(UserService.normalizeEmail(authenticatedEmail))
				.orElseThrow(() -> new IllegalStateException("Authenticated account could not be found."));
	}

	private ProfileView toProfileView(User user) {
		Department department = user.getDepartment();
		return new ProfileView(user.getName(), user.getEmail(), user.getRollNumber(),
				department == null ? null : department.getId(),
				department == null ? null : department.getDepartmentName(),
				user.getAcademicYear(), user.getRole(), isProfileComplete(user));
	}

	private boolean isProfileComplete(User user) {
		return user.getRole() != UserRole.STUDENT
				|| (user.getRollNumber() != null && !user.getRollNumber().isBlank()
						&& user.getDepartment() != null && user.getAcademicYear() != null);
	}

	private String initials(String displayName) {
		String[] words = displayName.trim().split("\\s+");
		if (words.length == 1) {
			return words[0].substring(0, 1).toUpperCase(Locale.ROOT);
		}
		return (words[0].substring(0, 1) + words[words.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
	}

	public enum ProfileUpdateResult {
		UPDATED,
		EMAIL_ALREADY_EXISTS,
		ROLL_NUMBER_REQUIRED,
		ROLL_NUMBER_ALREADY_EXISTS,
		DEPARTMENT_REQUIRED,
		DEPARTMENT_NOT_FOUND,
		ACADEMIC_YEAR_REQUIRED
	}
}
