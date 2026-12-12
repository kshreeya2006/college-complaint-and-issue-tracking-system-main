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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

import com.collegecomplaint.system.dto.ComplaintStatusUpdateForm;
import com.collegecomplaint.system.dto.ComplaintSuggestionUpdateForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.service.ComplaintService;
import com.collegecomplaint.system.service.ComplaintService.ComplaintDetails;
import com.collegecomplaint.system.service.ComplaintService.SuggestionUpdateResult;
import com.collegecomplaint.system.service.ComplaintService.StatusUpdateResult;

import jakarta.validation.Valid;

@Controller
public class AdminComplaintController {

	private final ComplaintService complaintService;

	public AdminComplaintController(ComplaintService complaintService) {
		this.complaintService = complaintService;
	}

	@ModelAttribute("statuses")
	public ComplaintStatus[] statuses() {
		return ComplaintStatus.values();
	}

	@GetMapping("/admin/complaints")
	public String complaintList(Model model) {
		model.addAttribute("complaints", complaintService.findAllComplaints());
		return "admin-complaint-list";
	}

	@GetMapping("/admin/complaints/{id}")
	public String complaintDetails(@PathVariable Long id, Model model) {
		ComplaintDetails details = findComplaintDetails(id);
		model.addAttribute("complaint", details.complaint());
		model.addAttribute("history", details.history());
		model.addAttribute("hasComplaintImage", complaintService.hasComplaintImage(id));
		addResolutionFeedback(model, id);
		model.addAttribute("statusUpdateForm", createStatusUpdateForm(details.complaint()));
		addSuggestionReviewData(model, details.complaint());
		return "admin-complaint-details";
	}

	@PostMapping("/admin/complaints/{id}/status")
	public String updateStatus(@PathVariable Long id,
			@Valid @ModelAttribute("statusUpdateForm") ComplaintStatusUpdateForm form,
			BindingResult bindingResult, Authentication authentication, Model model,
			RedirectAttributes redirectAttributes) {
		if (bindingResult.hasErrors()) {
			ComplaintDetails details = findComplaintDetails(id);
			model.addAttribute("complaint", details.complaint());
			model.addAttribute("history", details.history());
			model.addAttribute("hasComplaintImage", complaintService.hasComplaintImage(id));
			addResolutionFeedback(model, id);
			addSuggestionReviewData(model, details.complaint());
			return "admin-complaint-details";
		}

		StatusUpdateResult result = complaintService.updateStatus(id, form.getStatus(),
				form.getRemarks(), authentication.getName());
		if (result == StatusUpdateResult.NOT_FOUND) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		redirectAttributes.addFlashAttribute("statusMessage",
				result == StatusUpdateResult.UPDATED
						? "Complaint status updated."
						: "The complaint already has that status; no history entry was added.");
		return "redirect:/admin/complaints/" + id;
	}

	@PostMapping("/admin/complaints/{id}/suggestions")
	public String updateSuggestions(@PathVariable Long id,
			@Valid @ModelAttribute("suggestionUpdateForm") ComplaintSuggestionUpdateForm form,
			BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
		if (bindingResult.hasErrors()) {
			return renderComplaintDetailsWithErrors(id, form, model);
		}

		SuggestionUpdateResult result = complaintService.updateSuggestions(id, form.getCategory(), form.getUrgency(),
				form.getDepartmentId());
		if (result == SuggestionUpdateResult.NOT_FOUND) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		if (result == SuggestionUpdateResult.INVALID_DEPARTMENT) {
			bindingResult.rejectValue("departmentId", "invalid", "Select an available department.");
			return renderComplaintDetailsWithErrors(id, form, model);
		}

		redirectAttributes.addFlashAttribute("suggestionMessage", "Classifier suggestions updated.");
		return "redirect:/admin/complaints/" + id;
	}

	private String renderComplaintDetailsWithErrors(Long id, ComplaintSuggestionUpdateForm form, Model model) {
		ComplaintDetails details = findComplaintDetails(id);
		model.addAttribute("complaint", details.complaint());
		model.addAttribute("history", details.history());
		model.addAttribute("hasComplaintImage", complaintService.hasComplaintImage(id));
		addResolutionFeedback(model, id);
		model.addAttribute("statusUpdateForm", createStatusUpdateForm(details.complaint()));
		model.addAttribute("suggestionUpdateForm", form);
		addSuggestionReviewData(model, details.complaint());
		return "admin-complaint-details";
	}

	private void addSuggestionReviewData(Model model, Complaint complaint) {
		model.addAttribute("categories", ComplaintCategory.values());
		model.addAttribute("urgencyLevels", UrgencyLevel.values());
		model.addAttribute("departments", complaintService.findAllDepartments());
		if (!model.containsAttribute("suggestionUpdateForm")) {
			ComplaintSuggestionUpdateForm form = new ComplaintSuggestionUpdateForm();
			form.setCategory(complaint.getSuggestedCategory());
			form.setUrgency(complaint.getSuggestedUrgency());
			if (complaint.getSuggestedDepartment() != null) {
				form.setDepartmentId(complaint.getSuggestedDepartment().getId());
			}
			model.addAttribute("suggestionUpdateForm", form);
		}
	}

	private void addResolutionFeedback(Model model, Long complaintId) {
		model.addAttribute("resolutionFeedback", complaintService.findResolutionFeedback(complaintId));
	}

	private ComplaintStatusUpdateForm createStatusUpdateForm(Complaint complaint) {
		ComplaintStatusUpdateForm form = new ComplaintStatusUpdateForm();
		form.setStatus(complaint.getStatus());
		return form;
	}

	private ComplaintDetails findComplaintDetails(Long id) {
		return complaintService.findAdminComplaint(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}
}
