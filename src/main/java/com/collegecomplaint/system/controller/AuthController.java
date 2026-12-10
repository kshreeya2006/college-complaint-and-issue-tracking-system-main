package com.collegecomplaint.system.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.collegecomplaint.system.dto.RegistrationForm;
import com.collegecomplaint.system.service.UserService;

import jakarta.validation.Valid;

@Controller
public class AuthController {

	private final UserService userService;

	public AuthController(UserService userService) {
		this.userService = userService;
	}

	@GetMapping("/login")
	public String login() {
		return "login";
	}

	@GetMapping("/register")
	public String registerForm(Model model) {
		model.addAttribute("registrationForm", new RegistrationForm());
		return "register";
	}

	@PostMapping("/register")
	public String register(@Valid @ModelAttribute("registrationForm") RegistrationForm registrationForm,
			BindingResult bindingResult) {
		if (bindingResult.hasErrors()) {
			return "register";
		}

		boolean registered = userService.registerStudent(registrationForm.getName(),
				registrationForm.getEmail(), registrationForm.getPassword());
		if (!registered) {
			bindingResult.rejectValue("email", "duplicate",
					"An account with this email address is already registered.");
			return "register";
		}

		return "redirect:/login?registered";
	}
}
