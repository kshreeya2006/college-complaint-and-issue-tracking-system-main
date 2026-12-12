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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ResolutionResponse;
import com.collegecomplaint.system.service.ComplaintService;
import com.collegecomplaint.system.service.ComplaintService.ComplaintDetails;
import com.collegecomplaint.system.service.ComplaintService.ResolutionFeedbackResult;
import com.collegecomplaint.system.service.ComplaintService.SubmissionResult;
import com.collegecomplaint.system.service.ComplaintImageStorageService.ImageStorageException;
import com.collegecomplaint.system.service.ComplaintImageStorageService.InvalidImageException;
import com.collegecomplaint.system.service.ComplaintImageStorageService.StagedImageException;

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
			BindingResult bindingResult, Authentication authentication, Model model,
			RedirectAttributes redirectAttributes,
			@RequestParam(name = "duplicateDecision", required = false) String duplicateDecision) {
		if ("cancel".equals(duplicateDecision)) {
			if (complaintForm.getStagedImageToken() != null
					&& !complaintForm.getStagedImageToken().isBlank()) {
				complaintService.discardStagedComplaintImage(
						complaintForm.getStagedImageToken(), authentication.getName());
			}
			complaintForm.setDuplicateCandidateId(null);
			complaintForm.setStagedImageToken(null);
			return "complaint-form";
		}
		if (duplicateDecision != null && !"submit-anyway".equals(duplicateDecision)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		if (bindingResult.hasErrors()) {
			return "complaint-form";
		}

		if ((complaintForm.getStagedImageToken() == null || complaintForm.getStagedImageToken().isBlank())
				&& complaintForm.getImage() != null && !complaintForm.getImage().isEmpty()) {
			try {
				complaintForm.setStagedImageToken(
						complaintService.stageComplaintImage(complaintForm.getImage(), authentication.getName()));
			} catch (InvalidImageException exception) {
				bindingResult.rejectValue("image", "invalid", exception.getMessage());
				return "complaint-form";
			} catch (ImageStorageException exception) {
				bindingResult.reject("imageUpload", "The image could not be stored. Please try again.");
				return "complaint-form";
			}
		}

		Long confirmedDuplicateId = "submit-anyway".equals(duplicateDecision)
				? complaintForm.getDuplicateCandidateId()
				: null;
		SubmissionResult result;
		try {
			result = complaintService.submitComplaint(
					complaintForm, authentication.getName(), confirmedDuplicateId,
					complaintForm.getStagedImageToken());
		} catch (StagedImageException exception) {
			complaintForm.setStagedImageToken(null);
			bindingResult.reject("imageUpload", exception.getMessage());
			return "complaint-form";
		} catch (ImageStorageException exception) {
			bindingResult.reject("imageUpload", "The image could not be stored. Please try again.");
			return "complaint-form";
		}
		if (result.duplicateNotice() != null) {
			complaintForm.setDuplicateCandidateId(result.duplicateNotice().complaintId());
			model.addAttribute("duplicateNotice", result.duplicateNotice());
			return "complaint-form";
		}
		if (result.previousDuplicateNoLongerActive()) {
			redirectAttributes.addFlashAttribute("duplicateNoLongerActive", true);
		}
		return "redirect:/student/complaints/" + result.complaint().getId() + "?submitted";
	}

	@GetMapping("/student/complaints/{id}")
	public String complaintDetails(@PathVariable Long id, Authentication authentication, Model model) {
		ComplaintDetails details = complaintService.findStudentComplaint(id, authentication.getName())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("complaint", details.complaint());
		model.addAttribute("history", details.history());
		model.addAttribute("hasComplaintImage", complaintService.hasComplaintImage(id));
		return "student-complaint-details";
	}

	@PostMapping("/student/complaints/{complaintId}/resolution-feedback/{feedbackId}")
	public String respondToResolution(@PathVariable Long complaintId, @PathVariable Long feedbackId,
			@RequestParam("response") String responseValue, Authentication authentication,
			RedirectAttributes redirectAttributes) {
		ResolutionResponse response = switch (responseValue) {
			case "CONFIRMED" -> ResolutionResponse.CONFIRMED;
			case "NOT_RESOLVED" -> ResolutionResponse.NOT_RESOLVED;
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid resolution response.");
		};

		ResolutionFeedbackResult result = complaintService.respondToResolutionFeedback(
				complaintId, feedbackId, response, authentication.getName());
		switch (result) {
			case NOT_FOUND, NOT_OWNER -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
			case NOT_CURRENTLY_RESOLVED, ALREADY_ANSWERED, FEEDBACK_NOT_CURRENT ->
				throw new ResponseStatusException(HttpStatus.CONFLICT,
						"This resolution is no longer awaiting a response.");
			case INVALID_RESPONSE -> throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST, "Invalid resolution response.");
			case CONFIRMED -> redirectAttributes.addFlashAttribute(
					"resolutionFeedbackMessage", "Thank you for confirming that the complaint is resolved.");
			case REOPENED -> redirectAttributes.addFlashAttribute(
					"resolutionFeedbackMessage", "The complaint has been reopened and is now IN_PROGRESS.");
		}
		return "redirect:/student/dashboard";
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public String handleOversizedUpload(Model model) {
		model.addAttribute("complaintForm", new ComplaintForm());
		model.addAttribute("uploadError", "Images must be 5 MB or smaller.");
		return "complaint-form";
	}
}
