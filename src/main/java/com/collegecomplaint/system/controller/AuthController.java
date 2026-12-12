package com.collegecomplaint.system.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.collegecomplaint.system.entity.AcademicYear;
import com.collegecomplaint.system.entity.StudentDepartment;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.dto.RegistrationForm;
import com.collegecomplaint.system.service.UserService;
import com.collegecomplaint.system.service.UserService.RegistrationResult;

import jakarta.validation.Valid;

@Controller
public class AuthController {

	private final UserService userService;
	private final DepartmentRepository departmentRepository;

	public AuthController(UserService userService, DepartmentRepository departmentRepository) {
		this.userService = userService;
		this.departmentRepository = departmentRepository;
	}

	@GetMapping("/login")
	public String login() {
		return "login";
	}

	@GetMapping("/register")
	public String registerForm(Model model) {
		model.addAttribute("registrationForm", new RegistrationForm());
		populateRegistrationOptions(model);
		return "register";
	}

	@PostMapping("/register")
	public String register(@Valid @ModelAttribute("registrationForm") RegistrationForm registrationForm,
			BindingResult bindingResult, Model model) {
		if (bindingResult.hasErrors()) {
			populateRegistrationOptions(model);
			return "register";
		}

		RegistrationResult result = userService.registerStudent(registrationForm.getName(),
				registrationForm.getEmail(), registrationForm.getRollNumber(), registrationForm.getDepartmentId(),
				registrationForm.getAcademicYear(), registrationForm.getPassword());
		switch (result) {
			case EMAIL_ALREADY_EXISTS -> bindingResult.rejectValue("email", "duplicate",
					"An account with this email address is already registered.");
			case ROLL_NUMBER_ALREADY_EXISTS -> bindingResult.rejectValue("rollNumber", "duplicate",
					"An account with this college roll number is already registered.");
			case DEPARTMENT_NOT_FOUND -> bindingResult.rejectValue("departmentId", "invalid",
					"Select an available department.");
			case REGISTERED -> {
				return "redirect:/login?registered";
			}
		}

		populateRegistrationOptions(model);
		return "register";
	}

	private void populateRegistrationOptions(Model model) {
		model.addAttribute("departments",
				departmentRepository.findAllByDepartmentNameInOrderByDepartmentNameAsc(StudentDepartment.names()));
		model.addAttribute("academicYears", AcademicYear.values());
	}
}
