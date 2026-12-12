package com.collegecomplaint.system.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintImage;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintImageRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintImageStorageService;
import com.collegecomplaint.system.service.ComplaintService;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComplaintImageSubmissionIntegrationTest {

	private static final String STUDENT_EMAIL = "image-flow@example.edu";

	@Autowired
	private StudentComplaintController controller;

	@Autowired
	private ComplaintService complaintService;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private ComplaintImageRepository complaintImageRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private ComplaintImageStorageService storageService;

	@Test
	void newComplaintPageRendersWithMultipartFormAndImageField() throws Exception {
		mockMvc.perform(get("/student/complaints/new")
						.session(authenticatedStudentSession()))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("multipart/form-data")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"image\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Submit complaint")));
	}

	@Test
	void sharedNavigationAndThemeControlsRenderAcrossAllPages() throws Exception {
		String studentEmail = "ui-template-student@example.edu";
		createStudent(studentEmail);
		Complaint reviewFixture = complaintService.submitComplaint(
				form("Review button styling check", "A test report for the admin review link."),
				studentEmail);

		mockMvc.perform(get("/login"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")));
		mockMvc.perform(get("/register"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")));
		mockMvc.perform(get("/student/dashboard")
						.session(authenticatedSession(studentEmail, "STUDENT")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("My complaints")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("student-dashboard")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("student-submit-cta")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")));
		mockMvc.perform(get("/admin/dashboard")
						.session(authenticatedSession("ui-template-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Dashboard")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("admin-dashboard")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("admin-dashboard-cta")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")));
		mockMvc.perform(get("/admin/complaints")
						.session(authenticatedSession("ui-template-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Complaint queue")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("class=\"review-action\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"href=\"/admin/complaints/" + reviewFixture.getId() + "\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")));
		mockMvc.perform(get("/department/dashboard")
						.session(authenticatedSession("ui-template-staff@example.edu", "DEPARTMENT_STAFF")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-theme-toggle")));
	}

	@Test
	void duplicateWarningPreservesStagedImageAndSubmitAnywayReusesIt() throws IOException {
		User student = createStudent(STUDENT_EMAIL);
		Complaint existing = complaintService.submitComplaint(
				form("Library projector", "The projector is unavailable."), STUDENT_EMAIL);
		ComplaintForm initialSubmission = form("Library projector", "The projector is unavailable.");
		initialSubmission.setImage(pngUpload());

		String warningView = submit(initialSubmission, STUDENT_EMAIL, null);

		assertEquals("complaint-form", warningView);
		assertEquals(existing.getId(), initialSubmission.getDuplicateCandidateId());
		String stagedToken = initialSubmission.getStagedImageToken();
		assertNotNull(stagedToken);
		assertEquals(1, countFiles(storageService.getStorageDirectory().resolve(".staging")));
		assertEquals(1, complaintRepository.findAllBySubmittedByIdOrderByCreatedAtDesc(student.getId()).size());

		ComplaintForm confirmation = form("Library projector", "The projector is unavailable.");
		confirmation.setDuplicateCandidateId(existing.getId());
		confirmation.setStagedImageToken(stagedToken);
		String redirect = submit(confirmation, STUDENT_EMAIL, "submit-anyway");

		assertTrue(redirect.startsWith("redirect:/student/complaints/"));
		Long createdComplaintId = complaintIdFromRedirect(redirect);
		Complaint createdComplaint = complaintRepository.findById(createdComplaintId).orElseThrow();
		assertEquals(existing.getId(), createdComplaint.getDuplicateOf().getId());
		ComplaintImage image = complaintImageRepository.findByComplaint_Id(createdComplaintId).orElseThrow();
		assertEquals("image/png", image.getMediaType());
		assertTrue(Files.exists(storageService.getStorageDirectory().resolve(image.getStorageFilename())));
		assertEquals(0, countFiles(storageService.getStorageDirectory().resolve(".staging")));
		assertEquals(1, countStoredImages());
	}

	@Test
	void cancellingDuplicateWarningRemovesStagedImage() throws IOException {
		createStudent("image-cancel@example.edu");
		complaintService.submitComplaint(
				form("Broken microphone", "The lecture hall microphone is broken."),
				"image-cancel@example.edu");
		ComplaintForm initialSubmission = form(
				"Broken microphone", "The lecture hall microphone is broken.");
		initialSubmission.setImage(pngUpload());

		assertEquals("complaint-form", submit(initialSubmission, "image-cancel@example.edu", null));
		String stagedToken = initialSubmission.getStagedImageToken();
		assertEquals(1, countFiles(storageService.getStorageDirectory().resolve(".staging")));

		initialSubmission.setStagedImageToken(stagedToken);
		String view = submit(initialSubmission, "image-cancel@example.edu", "cancel");

		assertEquals("complaint-form", view);
		assertEquals(0, countFiles(storageService.getStorageDirectory().resolve(".staging")));
	}

	private String submit(ComplaintForm form, String email, String decision) {
		Authentication authentication = mock(Authentication.class);
		when(authentication.getName()).thenReturn(email);
		ExtendedModelMap model = new ExtendedModelMap();
		return controller.submitComplaint(form, new BeanPropertyBindingResult(form, "complaintForm"),
				authentication, model, new RedirectAttributesModelMap(), decision);
	}

	private User createStudent(String email) {
		User student = new User();
		student.setName("Image Flow Student");
		student.setEmail(email);
		student.setPassword("test-password");
		student.setRole(UserRole.STUDENT);
		return userRepository.saveAndFlush(student);
	}

	private ComplaintForm form(String title, String description) {
		ComplaintForm form = new ComplaintForm();
		form.setTitle(title);
		form.setDescription(description);
		form.setCategory(ComplaintCategory.ACADEMIC);
		return form;
	}

	private MultipartFile pngUpload() throws IOException {
		BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return new MockMultipartFile("image", "campus.png", "image/png", output.toByteArray());
	}

	private long countFiles(Path directory) throws IOException {
		try (Stream<Path> paths = Files.list(directory)) {
			return paths.count();
		}
	}

	private long countStoredImages() throws IOException {
		try (Stream<Path> paths = Files.list(storageService.getStorageDirectory())) {
			return paths.filter(path -> !path.getFileName().toString().equals(".staging")).count();
		}
	}

	private Long complaintIdFromRedirect(String redirect) {
		String id = redirect.substring("redirect:/student/complaints/".length());
		return Long.valueOf(id.substring(0, id.indexOf('?')));
	}

	private MockHttpSession authenticatedStudentSession() {
		return authenticatedSession(STUDENT_EMAIL, "STUDENT");
	}

	private MockHttpSession authenticatedSession(String email, String role) {
		TestingAuthenticationToken authentication = new TestingAuthenticationToken(
				email, null, "ROLE_" + role);
		authentication.setAuthenticated(true);
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
		return session;
	}
}
