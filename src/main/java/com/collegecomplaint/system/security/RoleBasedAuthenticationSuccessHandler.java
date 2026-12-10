package com.collegecomplaint.system.security;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class RoleBasedAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException, ServletException {
		String dashboard = authentication.getAuthorities().stream()
				.map(authority -> authority.getAuthority())
				.filter(authority -> authority.equals("ROLE_STUDENT")
						|| authority.equals("ROLE_ADMIN")
						|| authority.equals("ROLE_DEPARTMENT_STAFF"))
				.map(authority -> switch (authority) {
					case "ROLE_STUDENT" -> "/student/dashboard";
					case "ROLE_ADMIN" -> "/admin/dashboard";
					case "ROLE_DEPARTMENT_STAFF" -> "/department/dashboard";
					default -> throw new IllegalStateException("Unsupported authority.");
				})
				.findFirst()
				.orElse(null);

		if (dashboard == null) {
			response.sendError(HttpServletResponse.SC_FORBIDDEN);
			return;
		}

		response.sendRedirect(request.getContextPath() + dashboard);
	}
}
