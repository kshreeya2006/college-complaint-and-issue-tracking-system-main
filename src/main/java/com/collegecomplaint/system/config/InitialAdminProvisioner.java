package com.collegecomplaint.system.config;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.UserService;

@Component
public class InitialAdminProvisioner implements ApplicationRunner {

	private static final Logger logger = LoggerFactory.getLogger(InitialAdminProvisioner.class);

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final String adminName;
	private final String adminEmail;
	private final String adminPassword;

	public InitialAdminProvisioner(UserRepository userRepository, PasswordEncoder passwordEncoder,
			@Value("${APP_INITIAL_ADMIN_NAME:}") String adminName,
			@Value("${APP_INITIAL_ADMIN_EMAIL:}") String adminEmail,
			@Value("${APP_INITIAL_ADMIN_PASSWORD:}") String adminPassword) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.adminName = adminName;
		this.adminEmail = adminEmail;
		this.adminPassword = adminPassword;
	}

	@Override
	public void run(ApplicationArguments args) {
		List<String> missingVariables = new ArrayList<>();
		if (adminName.isBlank()) {
			missingVariables.add("APP_INITIAL_ADMIN_NAME");
		}
		if (adminEmail.isBlank()) {
			missingVariables.add("APP_INITIAL_ADMIN_EMAIL");
		}
		if (adminPassword.isBlank()) {
			missingVariables.add("APP_INITIAL_ADMIN_PASSWORD");
		}

		if (missingVariables.size() == 3) {
			logger.info("Initial admin provisioning skipped because no admin variables are configured.");
			return;
		}
		if (!missingVariables.isEmpty()) {
			throw new IllegalStateException("Initial admin provisioning requires all three variables; missing: "
					+ String.join(", ", missingVariables));
		}

		String normalizedEmail = UserService.normalizeEmail(adminEmail);
		if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
			logger.info("Initial admin provisioning skipped because an account with that email already exists.");
			return;
		}

		User admin = new User();
		admin.setName(adminName.trim());
		admin.setEmail(normalizedEmail);
		admin.setPassword(passwordEncoder.encode(adminPassword));
		admin.setRole(UserRole.ADMIN);
		userRepository.save(admin);
		logger.info("Initial admin account created.");
	}
}
