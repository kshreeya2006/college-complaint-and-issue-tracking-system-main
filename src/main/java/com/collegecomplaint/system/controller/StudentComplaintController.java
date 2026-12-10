package com.collegecomplaint.system.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.service.ComplaintService;
import com.collegecomplaint.system.service.ComplaintService.ComplaintDetails;

import jakarta.validation.Valid;

@Controller
public class StudentComplaintController {

	private final ComplaintService complaintService;

	public StudentComplaintController(ComplaintService complaintService) {
		this.complaintService = complaintService;
	}

	@ModelAttribute("categories")
	public ComplaintCategory[] categories() {
		return ComplaintCategory.values();
	}

	@GetMapping("/student/complaints/new")
	public String newComplaint(Model model) {
		model.addAttribute("complaintForm", new ComplaintForm());
		return "complaint-form";
	}

	@PostMapping("/student/complaints")
	public String submitComplaint(@Valid @ModelAttribute("complaintForm") ComplaintForm complaintForm,
			BindingResult bindingResult, Authentication authentication) {
		if (bindingResult.hasErrors()) {
			return "complaint-form";
		}

		var complaint = complaintService.submitComplaint(complaintForm, authentication.getName());
		return "redirect:/student/complaints/" + complaint.getId() + "?submitted";
	}

	@GetMapping("/student/complaints/{id}")
	public String complaintDetails(@PathVariable Long id, Authentication authentication, Model model) {
		ComplaintDetails details = complaintService.findStudentComplaint(id, authentication.getName())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("complaint", details.complaint());
		model.addAttribute("history", details.history());
		return "student-complaint-details";
	}
}
