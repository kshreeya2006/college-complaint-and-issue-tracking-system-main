package com.collegecomplaint.system.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.collegecomplaint.system.dto.analytics.AnalyticsPeriod;
import com.collegecomplaint.system.dto.analytics.ComplaintAnalytics;
import com.collegecomplaint.system.service.ComplaintAnalyticsService;

@Controller
public class AdminAnalyticsController {

	private final ComplaintAnalyticsService complaintAnalyticsService;

	public AdminAnalyticsController(ComplaintAnalyticsService complaintAnalyticsService) {
		this.complaintAnalyticsService = complaintAnalyticsService;
	}

	@GetMapping("/admin/analytics")
	public String analytics(
			@RequestParam(required = false) String period,
			@RequestParam(required = false) String startDate,
			@RequestParam(required = false) String endDate,
			Model model) {
		String selectedPeriod = period == null || period.isBlank()
				? AnalyticsPeriod.ALL_TIME.name()
				: period.trim();
		AnalyticsPeriod requestedPeriod = null;
		boolean validPeriod = true;
		String filterError = null;

		try {
			requestedPeriod = AnalyticsPeriod.valueOf(selectedPeriod.toUpperCase(Locale.ROOT));
			selectedPeriod = requestedPeriod.name();
		} catch (IllegalArgumentException exception) {
			validPeriod = false;
			filterError = "Choose one of the available analytics date filters.";
		}

		AnalyticsPeriod appliedPeriod = requestedPeriod == null
				? AnalyticsPeriod.ALL_TIME
				: requestedPeriod;
		ComplaintAnalytics analytics;
		try {
			LocalDate customStart = appliedPeriod == AnalyticsPeriod.CUSTOM
					? parseDate(startDate, "Start date")
					: null;
			LocalDate customEnd = appliedPeriod == AnalyticsPeriod.CUSTOM
					? parseDate(endDate, "End date")
					: null;
			analytics = complaintAnalyticsService.getAnalytics(appliedPeriod, customStart, customEnd);
		} catch (IllegalArgumentException exception) {
			if (filterError == null) {
				filterError = exception.getMessage();
			}
			appliedPeriod = AnalyticsPeriod.ALL_TIME;
			analytics = complaintAnalyticsService.getAnalytics(AnalyticsPeriod.ALL_TIME, null, null);
		}

		model.addAttribute("analytics", analytics);
		model.addAttribute("selectedPeriod", selectedPeriod);
		model.addAttribute("validPeriod", validPeriod);
		model.addAttribute("appliedPeriod", appliedPeriod);
		model.addAttribute("appliedPeriodLabel", periodLabel(appliedPeriod));
		model.addAttribute("startDateInput", startDate == null ? "" : startDate);
		model.addAttribute("endDateInput", endDate == null ? "" : endDate);
		model.addAttribute("filterError", filterError);
		model.addAttribute("analyticsPage", true);
		return "admin-analytics";
	}

	private LocalDate parseDate(String value, String label) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(value);
		} catch (DateTimeParseException exception) {
			throw new IllegalArgumentException(label + " must use the YYYY-MM-DD format.");
		}
	}

	private String periodLabel(AnalyticsPeriod period) {
		return switch (period) {
			case LAST_7_DAYS -> "Last 7 days";
			case LAST_30_DAYS -> "Last 30 days";
			case LAST_3_MONTHS -> "Last 3 months";
			case LAST_6_MONTHS -> "Last 6 months";
			case THIS_ACADEMIC_YEAR -> "This academic year";
			case ALL_TIME -> "All time";
			case CUSTOM -> "Custom date range";
		};
	}
}
