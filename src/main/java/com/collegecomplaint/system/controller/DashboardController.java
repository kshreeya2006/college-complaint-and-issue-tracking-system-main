package com.collegecomplaint.system.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.collegecomplaint.system.service.ComplaintService;
import com.collegecomplaint.system.service.ComplaintService.AdminDashboard;
import com.collegecomplaint.system.service.ComplaintService.StudentDashboard;

@Controller
public class DashboardController {

	private final ComplaintService complaintService;

	public DashboardController(ComplaintService complaintService) {
		this.complaintService = complaintService;
	}

	@GetMapping("/student/dashboard")
	public String studentDashboard(Authentication authentication, Model model) {
		StudentDashboard dashboard = complaintService.getStudentDashboard(authentication.getName());
		model.addAttribute("totalComplaints", dashboard.total());
		model.addAttribute("pendingComplaints", dashboard.pending());
		model.addAttribute("resolvedComplaints", dashboard.resolved());
		model.addAttribute("complaints", dashboard.complaints());
		model.addAttribute("pendingResolutionFeedbackIds", dashboard.pendingResolutionFeedbackIds());
		return "student-dashboard";
	}

	@GetMapping("/admin/dashboard")
	public String adminDashboard(Model model) {
		AdminDashboard dashboard = complaintService.getAdminDashboard();
		model.addAttribute("totalComplaints", dashboard.total());
		model.addAttribute("submittedComplaints", dashboard.submitted());
		model.addAttribute("inProgressComplaints", dashboard.inProgress());
		model.addAttribute("resolvedComplaints", dashboard.resolved());
		return "admin-dashboard";
	}

	@GetMapping("/department/dashboard")
	public String departmentDashboard() {
		return "department-dashboard";
	}
}
