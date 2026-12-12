package com.collegecomplaint.system.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.collegecomplaint.system.service.ProfileService;

import jakarta.servlet.http.HttpServletRequest;

@ControllerAdvice(annotations = Controller.class)
public class AuthenticatedPageModelAdvice {

	private static final Logger logger = LoggerFactory.getLogger(AuthenticatedPageModelAdvice.class);

	private final ProfileService profileService;

	public AuthenticatedPageModelAdvice(ProfileService profileService) {
		this.profileService = profileService;
	}

	@ModelAttribute
	public void addApplicationNavigationModel(Authentication authentication,
			HttpServletRequest request, Model model) {
		String requestUri = request.getRequestURI();
		String contextPath = request.getContextPath();
		model.addAttribute("requestPath", requestUri.substring(contextPath.length()));

		if (authentication == null || !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken) {
			return;
		}
		profileService.getSidebarProfile(authentication.getName()).ifPresentOrElse(
				sidebarProfile -> model.addAttribute("sidebarProfile", sidebarProfile),
				() -> logger.warn("Authenticated account could not be resolved for sidebar navigation."));
	}
}
