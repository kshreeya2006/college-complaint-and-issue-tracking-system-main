package com.collegecomplaint.system.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintImage;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintImageRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.ComplaintImageStorageService;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComplaintImageControllerIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private ComplaintImageRepository imageRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private ComplaintImageStorageService storageService;

	private final List<Path> createdFiles = new ArrayList<>();

	@AfterEach
	void removeTestImages() throws IOException {
		for (Path path : createdFiles) {
			Files.deleteIfExists(path);
		}
	}

	@Test
	void submittingStudentCanRetrieveTheirImageWithSafeHeaders() throws Exception {
		User student = createStudent("image-owner-retrieval@example.edu");
		Complaint complaint = createComplaint(student);
		ComplaintImage image = createImage(complaint, true);

		mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId())
						.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isOk())
				.andExpect(content().contentType("image/png"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("Content-Disposition", "inline"))
				.andExpect(content().bytes(Files.readAllBytes(
						storageService.getStorageDirectory().resolve(image.getStorageFilename()))));
	}

	@Test
	void anotherStudentCannotRetrieveTheImageOrItsMetadata() throws Exception {
		User owner = createStudent("image-owner-denied@example.edu");
		User otherStudent = createStudent("image-other-denied@example.edu");
		Complaint complaint = createComplaint(owner);
		ComplaintImage image = createImage(complaint, true);

		MvcResult result = mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId())
						.session(authenticatedSession(otherStudent.getEmail(), "STUDENT")))
				.andExpect(status().isNotFound())
				.andReturn();

		assertFalse(result.getResponse().getContentAsString().contains(image.getStorageFilename()));
	}

	@Test
	void authenticatedAdministratorCanRetrieveTheImage() throws Exception {
		User owner = createStudent("image-owner-admin@example.edu");
		Complaint complaint = createComplaint(owner);
		ComplaintImage image = createImage(complaint, true);

		mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId())
						.session(authenticatedSession("image-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().contentType("image/png"))
				.andExpect(content().bytes(Files.readAllBytes(
						storageService.getStorageDirectory().resolve(image.getStorageFilename()))));
	}

	@Test
	void unauthenticatedRequestIsRedirectedToLogin() throws Exception {
		User owner = createStudent("image-owner-anonymous@example.edu");
		Complaint complaint = createComplaint(owner);
		createImage(complaint, true);

		mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId()))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/login"));
	}

	@Test
	void complaintWithoutImageReturnsNotFound() throws Exception {
		User student = createStudent("image-none@example.edu");
		Complaint complaint = createComplaint(student);

		mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId())
						.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isNotFound());
	}

	@Test
	void missingPhysicalImageReturnsNotFound() throws Exception {
		User student = createStudent("image-missing@example.edu");
		Complaint complaint = createComplaint(student);
		createImage(complaint, false);

		mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId())
						.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isNotFound());
	}

	@Test
	void maliciousStoredFilenameCannotEscapePrivateDirectory() throws Exception {
		User student = createStudent("image-traversal@example.edu");
		Complaint complaint = createComplaint(student);
		Path outsideImage = storageService.getStorageDirectory().resolveSibling("outside-image.png");
		byte[] sentinel = pngBytes();
		Files.write(outsideImage, sentinel);
		createdFiles.add(outsideImage);
		ComplaintImage image = new ComplaintImage();
		image.setComplaint(complaint);
		image.setStorageFilename("../outside-image.png");
		image.setMediaType("image/png");
		image.setFileSize(sentinel.length);
		imageRepository.saveAndFlush(image);

		mockMvc.perform(get("/complaints/{complaintId}/image", complaint.getId())
						.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isNotFound());
		assertTrue(Files.exists(outsideImage));
	}

	@Test
	void studentAndAdminDetailPagesRenderProtectedImageOnlyWhenPresent() throws Exception {
		User student = createStudent("image-pages@example.edu");
		Complaint complaintWithImage = createComplaint(student);
		createImage(complaintWithImage, true);
		Complaint complaintWithoutImage = createComplaint(student);

		String studentDetails = mockMvc.perform(get("/student/complaints/{id}", complaintWithImage.getId())
						.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertTrue(studentDetails.contains("/complaints/" + complaintWithImage.getId() + "/image"));
		assertTrue(studentDetails.contains("Attached image"));
		assertTrue(studentDetails.contains("data-theme-toggle"));

		String studentDetailsWithoutImage = mockMvc.perform(
						get("/student/complaints/{id}", complaintWithoutImage.getId())
								.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertFalse(studentDetailsWithoutImage.contains("Attached image"));
		assertFalse(studentDetailsWithoutImage.contains(
				"/complaints/" + complaintWithoutImage.getId() + "/image"));

		String adminDetails = mockMvc.perform(get("/admin/complaints/{id}", complaintWithImage.getId())
						.session(authenticatedSession("image-pages-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertTrue(adminDetails.contains("/complaints/" + complaintWithImage.getId() + "/image"));
		assertTrue(adminDetails.contains("Attached image"));
		assertTrue(adminDetails.contains("data-theme-toggle"));

		String adminDetailsWithoutImage = mockMvc.perform(get("/admin/complaints/{id}", complaintWithoutImage.getId())
						.session(authenticatedSession("image-pages-admin@example.edu", "ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertFalse(adminDetailsWithoutImage.contains("Attached image"));
		assertFalse(adminDetailsWithoutImage.contains(
				"/complaints/" + complaintWithoutImage.getId() + "/image"));
	}

	private User createStudent(String email) {
		User student = new User();
		student.setName("Image Retrieval Test Student");
		student.setEmail(email);
		student.setPassword("test-password");
		student.setRole(UserRole.STUDENT);
		return userRepository.saveAndFlush(student);
	}

	private Complaint createComplaint(User student) {
		Complaint complaint = new Complaint();
		complaint.setTitle("Image retrieval complaint");
		complaint.setDescription("Complaint for protected image endpoint tests.");
		complaint.setFinalCategory(ComplaintCategory.ACADEMIC);
		complaint.setStatus(ComplaintStatus.SUBMITTED);
		complaint.setSubmittedBy(student);
		return complaintRepository.saveAndFlush(complaint);
	}

	private ComplaintImage createImage(Complaint complaint, boolean createFile) throws IOException {
		byte[] imageBytes = pngBytes();
		ComplaintImage image = new ComplaintImage();
		image.setComplaint(complaint);
		image.setStorageFilename(UUID.randomUUID().toString());
		image.setMediaType("image/png");
		image.setFileSize(imageBytes.length);
		imageRepository.saveAndFlush(image);
		if (createFile) {
			Path imagePath = storageService.getStorageDirectory().resolve(image.getStorageFilename());
			Files.createDirectories(imagePath.getParent());
			Files.write(imagePath, imageBytes);
			createdFiles.add(imagePath);
		}
		return image;
	}

	private byte[] pngBytes() throws IOException {
		BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return output.toByteArray();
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
