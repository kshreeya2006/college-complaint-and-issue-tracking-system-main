package com.collegecomplaint.system.controller;

import java.util.Optional;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import com.collegecomplaint.system.entity.ComplaintImage;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.repository.ComplaintImageRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintImageStorageService;
import com.collegecomplaint.system.service.UserService;

@Controller
public class ComplaintImageController {

	private final ComplaintImageRepository complaintImageRepository;
	private final UserRepository userRepository;
	private final ComplaintImageStorageService imageStorageService;

	public ComplaintImageController(ComplaintImageRepository complaintImageRepository,
			UserRepository userRepository, ComplaintImageStorageService imageStorageService) {
		this.complaintImageRepository = complaintImageRepository;
		this.userRepository = userRepository;
		this.imageStorageService = imageStorageService;
	}

	@GetMapping("/complaints/{complaintId}/image")
	@Transactional(readOnly = true)
	public ResponseEntity<byte[]> getComplaintImage(
			@PathVariable Long complaintId, Authentication authentication) {
		if (authentication == null || !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}

		ComplaintImage image = complaintImageRepository.findByComplaint_Id(complaintId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!isAdministrator(authentication) && !isSubmittingStudent(image, authentication)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		MediaType mediaType = validatedMediaType(image.getMediaType());
		byte[] contents = imageStorageService.readStoredImage(image)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

		return ResponseEntity.ok()
				.contentType(mediaType)
				.header(HttpHeaders.CONTENT_DISPOSITION, "inline")
				.header("X-Content-Type-Options", "nosniff")
				.cacheControl(CacheControl.noStore())
				.body(contents);
	}

	private boolean isSubmittingStudent(ComplaintImage image, Authentication authentication) {
		Optional<User> user = userRepository.findByEmailIgnoreCase(
				UserService.normalizeEmail(authentication.getName()));
		return user.isPresent()
				&& user.get().getId().equals(image.getComplaint().getSubmittedBy().getId());
	}

	private boolean isAdministrator(Authentication authentication) {
		return authentication.getAuthorities().stream()
				.anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
	}

	private MediaType validatedMediaType(String mediaType) {
		if (MediaType.IMAGE_JPEG_VALUE.equals(mediaType)
				|| MediaType.IMAGE_PNG_VALUE.equals(mediaType)
				|| "image/webp".equals(mediaType)) {
			return MediaType.parseMediaType(mediaType);
		}
		throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}
}
