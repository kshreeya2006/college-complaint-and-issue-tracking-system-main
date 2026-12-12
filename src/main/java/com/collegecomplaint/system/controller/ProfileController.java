package com.collegecomplaint.system.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.collegecomplaint.system.dto.ProfileForm;
import com.collegecomplaint.system.dto.ProfileView;
import com.collegecomplaint.system.entity.AcademicYear;
import com.collegecomplaint.system.entity.StudentDepartment;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.service.ProfileService;
import com.collegecomplaint.system.service.ProfileService.ProfileUpdateResult;
import com.collegecomplaint.system.service.UserService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@Controller
public class ProfileController {

	private final ProfileService profileService;
	private final DepartmentRepository departmentRepository;
	private final UserDetailsService userDetailsService;
	private final SecurityContextRepository securityContextRepository;

	public ProfileController(ProfileService profileService, DepartmentRepository departmentRepository,
			UserDetailsService userDetailsService, SecurityContextRepository securityContextRepository) {
		this.profileService = profileService;
		this.departmentRepository = departmentRepository;
		this.userDetailsService = userDetailsService;
		this.securityContextRepository = securityContextRepository;
	}

	@GetMapping("/profile")
	public String profile(Authentication authentication, Model model) {
		ProfileView profile = profileService.getProfile(authentication.getName());
		ProfileForm form = new ProfileForm();
		form.setName(profile.name());
		form.setEmail(profile.email());
		form.setRollNumber(profile.rollNumber());
		form.setDepartmentId(profile.departmentId());
		form.setAcademicYear(profile.academicYear());
		return renderProfile(authentication.getName(), form, model);
	}

	@PostMapping("/profile")
	public String updateProfile(@Valid @ModelAttribute("profileForm") ProfileForm profileForm,
			BindingResult bindingResult, Authentication authentication, Model model,
			HttpServletRequest request, HttpServletResponse response) {
		if (bindingResult.hasErrors()) {
			return renderProfile(authentication.getName(), profileForm, model);
		}

		ProfileUpdateResult result = profileService.updateProfile(authentication.getName(), profileForm);
		if (result != ProfileUpdateResult.UPDATED) {
			addUpdateError(bindingResult, result);
			return renderProfile(authentication.getName(), profileForm, model);
		}

		String normalizedEmail = UserService.normalizeEmail(profileForm.getEmail());
		UserDetails updatedUser = userDetailsService.loadUserByUsername(normalizedEmail);
		UsernamePasswordAuthenticationToken updatedAuthentication =
				new UsernamePasswordAuthenticationToken(updatedUser, null, updatedUser.getAuthorities());
		updatedAuthentication.setDetails(authentication.getDetails());
		SecurityContext updatedContext = SecurityContextHolder.createEmptyContext();
		updatedContext.setAuthentication(updatedAuthentication);
		SecurityContextHolder.setContext(updatedContext);
		securityContextRepository.saveContext(updatedContext, request, response);
		return "redirect:/profile?updated";
	}

	private String renderProfile(String authenticatedEmail, ProfileForm form, Model model) {
		ProfileView profile = profileService.getProfile(authenticatedEmail);
		boolean student = profile.role() == UserRole.STUDENT;
		model.addAttribute("profile", profile);
		model.addAttribute("profileForm", form);
		model.addAttribute("studentProfile", student);
		if (student) {
			model.addAttribute("departments",
					departmentRepository.findAllByDepartmentNameInOrderByDepartmentNameAsc(StudentDepartment.names()));
			model.addAttribute("academicYears", AcademicYear.values());
		}
		return "profile";
	}

	private void addUpdateError(BindingResult bindingResult, ProfileUpdateResult result) {
		switch (result) {
			case EMAIL_ALREADY_EXISTS -> bindingResult.rejectValue("email", "duplicate",
					"An account with this email address is already registered.");
			case ROLL_NUMBER_REQUIRED -> bindingResult.rejectValue("rollNumber", "required",
					"College roll number is required.");
			case ROLL_NUMBER_ALREADY_EXISTS -> bindingResult.rejectValue("rollNumber", "duplicate",
					"An account with this college roll number is already registered.");
			case DEPARTMENT_REQUIRED -> bindingResult.rejectValue("departmentId", "required",
					"Select your department.");
			case DEPARTMENT_NOT_FOUND -> bindingResult.rejectValue("departmentId", "invalid",
					"Select an available department.");
			case ACADEMIC_YEAR_REQUIRED -> bindingResult.rejectValue("academicYear", "required",
					"Select your academic year.");
			case UPDATED -> {
			}
		}
	}
}
