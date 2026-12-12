package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UrgencyLevel;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.ComplaintHistoryRepository;
import com.collegecomplaint.system.repository.ComplaintImageRepository;
import com.collegecomplaint.system.repository.ComplaintRepository;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;
import com.collegecomplaint.system.service.classification.ClassificationSuggestion;
import com.collegecomplaint.system.service.classification.ComplaintClassifier;

class ComplaintServiceImagePersistenceFailureTest {

	private static final String STUDENT_EMAIL = "failure-test@example.edu";

	@TempDir
	Path temporaryDirectory;

	@Test
	void removesStoredFileWhenImageMetadataPersistenceFails() throws IOException {
		ComplaintRepository complaintRepository = mock(ComplaintRepository.class);
		ComplaintHistoryRepository historyRepository = mock(ComplaintHistoryRepository.class);
		ComplaintImageRepository imageRepository = mock(ComplaintImageRepository.class);
		DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
		UserRepository userRepository = mock(UserRepository.class);
		ComplaintClassifier classifier = mock(ComplaintClassifier.class);
		ComplaintImageStorageService storageService = new ComplaintImageStorageService(
				temporaryDirectory.resolve("private"), Duration.ofMinutes(15), Clock.systemUTC());

		User student = new User();
		student.setId(5L);
		student.setEmail(STUDENT_EMAIL);
		student.setRole(UserRole.STUDENT);
		when(userRepository.findByEmailIgnoreCase(STUDENT_EMAIL)).thenReturn(Optional.of(student));
		when(complaintRepository.findAllByFinalCategoryAndStatusInOrderByIdAsc(
				any(ComplaintCategory.class), anyCollection())).thenReturn(List.of());
		when(classifier.classify(anyString(), anyString())).thenReturn(
				new ClassificationSuggestion(ComplaintCategory.OTHER, UrgencyLevel.LOW,
						"General Administration"));
		Department department = new Department();
		department.setId(3L);
		department.setDepartmentName("General Administration");
		when(departmentRepository.findAllByDepartmentNameIgnoreCaseOrderByIdAsc("General Administration"))
				.thenReturn(List.of(department));
		when(complaintRepository.save(any(Complaint.class))).thenAnswer(invocation -> {
			Complaint complaint = invocation.getArgument(0);
			complaint.setId(20L);
			return complaint;
		});
		when(imageRepository.saveAndFlush(any())).thenThrow(
				new DataIntegrityViolationException("Expected test persistence failure"));

		ComplaintService complaintService = new ComplaintService(
				complaintRepository, historyRepository, departmentRepository, userRepository, classifier,
				imageRepository, storageService);
		ComplaintForm form = new ComplaintForm();
		form.setTitle("Broken projector");
		form.setDescription("The classroom projector does not turn on.");
		form.setCategory(ComplaintCategory.ACADEMIC);
		String token = complaintService.stageComplaintImage(pngUpload(), STUDENT_EMAIL);

		assertThrows(DataIntegrityViolationException.class,
				() -> complaintService.submitComplaint(form, STUDENT_EMAIL, null, token));
		assertEquals(0, countStoredFiles(storageService.getStorageDirectory()));
		assertEquals(0, countStoredFiles(storageService.getStorageDirectory().resolve(".staging")));
	}

	private MockMultipartFile pngUpload() throws IOException {
		BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return new MockMultipartFile("image", "proof.png", "image/png", output.toByteArray());
	}

	private long countStoredFiles(Path directory) throws IOException {
		if (!Files.exists(directory)) {
			return 0;
		}
		try (Stream<Path> paths = Files.list(directory)) {
			return paths.filter(path -> !path.getFileName().toString().equals(".staging")).count();
		}
	}
}
