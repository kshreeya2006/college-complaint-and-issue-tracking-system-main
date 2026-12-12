package com.collegecomplaint.system.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.collegecomplaint.system.entity.AcademicYear;
import com.collegecomplaint.system.entity.Department;
import com.collegecomplaint.system.entity.StudentDepartment;
import com.collegecomplaint.system.entity.User;
import com.collegecomplaint.system.entity.UserRole;
import com.collegecomplaint.system.repository.DepartmentRepository;
import com.collegecomplaint.system.repository.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountProfileIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DepartmentRepository departmentRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	void registrationCollectsAndPersistsRequiredStudentInformation() throws Exception {
		Department department = departmentRepository
				.findAllByDepartmentNameIgnoreCaseOrderByIdAsc("Computer Science Engineering").get(0);
		MvcResult formPage = mockMvc.perform(get("/register"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"rollNumber\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"departmentId\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"academicYear\"")))
				.andReturn();
		String registrationPage = formPage.getResponse().getContentAsString().replace("&amp;", "&");
		for (StudentDepartment studentDepartment : StudentDepartment.values()) {
			assertTrue(registrationPage.contains(studentDepartment.getDisplayName()));
		}
		assertFalse(registrationPage.contains("Academic Affairs"));
		CsrfToken csrfToken = csrfToken(formPage);
		MockHttpSession session = sessionFrom(formPage);

		mockMvc.perform(post("/register")
						.session(session)
						.param(csrfToken.getParameterName(), csrfToken.getToken())
						.param("name", "Taylor Student")
						.param("email", "taylor.student@example.edu")
						.param("rollNumber", "gcet-1001")
						.param("departmentId", department.getId().toString())
						.param("academicYear", "SECOND_YEAR")
						.param("password", "correct-horse")
						.param("confirmPassword", "correct-horse"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/login?registered"));

		User registered = userRepository.findByEmailIgnoreCase("taylor.student@example.edu").orElseThrow();
		assertEquals("GCET-1001", registered.getRollNumber());
		assertEquals(department.getId(), registered.getDepartment().getId());
		assertEquals(AcademicYear.SECOND_YEAR, registered.getAcademicYear());
		assertEquals(UserRole.STUDENT, registered.getRole());
		assertTrue(passwordEncoder.matches("correct-horse", registered.getPassword()));
	}

	@Test
	void registrationRejectsDuplicateEmailAndRollNumber() throws Exception {
		Department department = createDepartment("Unique Registration Department");
		createUser("existing-student@example.edu", UserRole.STUDENT, "Existing Student",
				"GCET-2001", department, AcademicYear.FIRST_YEAR);

		postRegistration("existing-student@example.edu", "GCET-2002", department)
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"An account with this email address is already registered.")));
		postRegistration("new-student@example.edu", "gcet-2001", department)
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"An account with this college roll number is already registered.")));
		assertFalse(userRepository.existsByEmailIgnoreCase("new-student@example.edu"));
	}

	@Test
	void registrationRequiresRollNumberDepartmentAndAcademicYear() throws Exception {
		MvcResult formPage = mockMvc.perform(get("/register")).andReturn();
		CsrfToken csrfToken = csrfToken(formPage);
		mockMvc.perform(post("/register")
						.session(sessionFrom(formPage))
						.param(csrfToken.getParameterName(), csrfToken.getToken())
						.param("name", "Incomplete Student")
						.param("email", "incomplete-student@example.edu")
						.param("password", "correct-horse")
						.param("confirmPassword", "correct-horse"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"College roll number is required.")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"Select your department.")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"Select your academic year.")));
		assertFalse(userRepository.existsByEmailIgnoreCase("incomplete-student@example.edu"));
	}

	@Test
	void legacyStudentCanCompleteOwnProfileAndCannotChangeRoleOrAnotherAccount() throws Exception {
		Department department = createDepartment("Profile Department");
		User student = createUser("legacy-student@example.edu", UserRole.STUDENT,
				"Legacy Student", null, null, null);
		User otherStudent = createUser("other-student@example.edu", UserRole.STUDENT,
				"Other Student", "GCET-3002", department, AcademicYear.THIRD_YEAR);
		String existingPasswordHash = student.getPassword();
		MockHttpSession session = authenticatedSession(student.getEmail(), "STUDENT");

		mockMvc.perform(get("/profile")
						.param("userId", otherStudent.getId().toString())
						.session(session))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Legacy Student")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Complete the required student information")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("other-student@example.edu"))))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString(existingPasswordHash))));

		CsrfToken csrfToken = csrfTokenFromProfile(session);
		mockMvc.perform(post("/profile")
						.session(session)
						.param(csrfToken.getParameterName(), csrfToken.getToken())
						.param("userId", otherStudent.getId().toString())
						.param("role", "ADMIN")
						.param("name", "Updated Legacy Student")
						.param("email", "updated-student@example.edu")
						.param("rollNumber", "GCET-3001")
						.param("departmentId", department.getId().toString())
						.param("academicYear", "FOURTH_YEAR"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/profile?updated"));

		User updated = userRepository.findByEmailIgnoreCase("updated-student@example.edu").orElseThrow();
		assertEquals(UserRole.STUDENT, updated.getRole());
		assertEquals("GCET-3001", updated.getRollNumber());
		assertEquals(AcademicYear.FOURTH_YEAR, updated.getAcademicYear());
		assertEquals(existingPasswordHash, updated.getPassword());
		assertEquals("Other Student", userRepository.findById(otherStudent.getId()).orElseThrow().getName());

		mockMvc.perform(get("/profile").session(session))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("updated-student@example.edu")));
	}

	@Test
	void profileUpdateRejectsDuplicateEmailAndRollNumber() throws Exception {
		Department department = createDepartment("Profile Uniqueness Department");
		User owner = createUser("profile-owner@example.edu", UserRole.STUDENT,
				"Profile Owner", "GCET-4001", department, AcademicYear.FIRST_YEAR);
		createUser("profile-other@example.edu", UserRole.STUDENT,
				"Other Profile", "GCET-4002", department, AcademicYear.SECOND_YEAR);
		MockHttpSession session = authenticatedSession(owner.getEmail(), "STUDENT");
		CsrfToken csrfToken = csrfTokenFromProfile(session);

		mockMvc.perform(post("/profile")
						.session(session)
						.param(csrfToken.getParameterName(), csrfToken.getToken())
						.param("name", "Profile Owner")
						.param("email", "profile-other@example.edu")
						.param("rollNumber", "GCET-4002")
						.param("departmentId", department.getId().toString())
						.param("academicYear", "FIRST_YEAR"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"An account with this email address is already registered.")));
		mockMvc.perform(post("/profile")
						.session(session)
						.param(csrfToken.getParameterName(), csrfToken.getToken())
						.param("name", "Profile Owner")
						.param("email", "new-profile-owner@example.edu")
						.param("rollNumber", "GCET-4002")
						.param("departmentId", department.getId().toString())
						.param("academicYear", "FIRST_YEAR"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"An account with this college roll number is already registered.")));

		User unchanged = userRepository.findById(owner.getId()).orElseThrow();
		assertEquals("profile-owner@example.edu", unchanged.getEmail());
		assertEquals("GCET-4001", unchanged.getRollNumber());
	}

	@Test
	void roleSpecificSidebarUsesExistingRoutesAndHighlightsCurrentPage() throws Exception {
		Department department = createDepartment("Sidebar Department");
		User student = createUser("sidebar-student@example.edu", UserRole.STUDENT,
				"Sidebar Student", null, null, null);
		User admin = createUser("sidebar-admin@example.edu", UserRole.ADMIN,
				"Sidebar Admin", null, null, null);
		User staff = createUser("sidebar-staff@example.edu", UserRole.DEPARTMENT_STAFF,
				"Sidebar Staff", null, department, null);

		mockMvc.perform(get("/student/dashboard")
						.session(authenticatedSession(student.getEmail(), "STUDENT")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Submit complaint")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("My complaints")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Sidebar Student")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("action=\"/logout\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("method=\"post\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("aria-current=\"page\"")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("/admin/analytics"))));

		mockMvc.perform(get("/admin/analytics")
						.session(authenticatedSession(admin.getEmail(), "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Complaint queue")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Analytics")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Sidebar Admin")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("/student/complaints/new"))));
		mockMvc.perform(get("/profile")
						.session(authenticatedSession(admin.getEmail(), "ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Administrator")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("Student information"))));

		mockMvc.perform(get("/department/dashboard")
						.session(authenticatedSession(staff.getEmail(), "DEPARTMENT_STAFF")))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("My profile")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Sidebar Staff")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("Assigned Complaints"))))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("Complaint History"))));
	}

	@Test
	void profileRequiresAuthenticationAndNonStudentsCannotEditStudentFields() throws Exception {
		Department department = createDepartment("Staff Profile Department");
		User staff = createUser("staff-profile@example.edu", UserRole.DEPARTMENT_STAFF,
				"Staff Profile", null, department, null);
		MockHttpSession session = authenticatedSession(staff.getEmail(), "DEPARTMENT_STAFF");

		mockMvc.perform(get("/profile"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/login"));
		mockMvc.perform(get("/profile").session(session))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Department staff")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Staff Profile Department")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("Student information"))));
		mockMvc.perform(post("/profile")
						.session(session)
						.param("name", "Forged Staff")
						.param("email", "forged-staff@example.edu"))
				.andExpect(status().isForbidden());

		CsrfToken csrfToken = csrfTokenFromProfile(session);
		mockMvc.perform(post("/profile")
						.session(session)
						.param(csrfToken.getParameterName(), csrfToken.getToken())
						.param("name", "Renamed Staff")
						.param("email", "renamed-staff@example.edu")
						.param("role", "ADMIN")
						.param("rollNumber", "FORGED-ROLL")
						.param("academicYear", "FOURTH_YEAR"))
				.andExpect(status().is3xxRedirection());

		User updatedStaff = userRepository.findByEmailIgnoreCase("renamed-staff@example.edu").orElseThrow();
		assertEquals(UserRole.DEPARTMENT_STAFF, updatedStaff.getRole());
		assertEquals(department.getId(), updatedStaff.getDepartment().getId());
		assertNull(updatedStaff.getRollNumber());
		assertNull(updatedStaff.getAcademicYear());
	}

	private org.springframework.test.web.servlet.ResultActions postRegistration(
			String email, String rollNumber, Department department) throws Exception {
		MvcResult formPage = mockMvc.perform(get("/register")).andReturn();
		CsrfToken csrfToken = csrfToken(formPage);
		return mockMvc.perform(post("/register")
				.session(sessionFrom(formPage))
				.param(csrfToken.getParameterName(), csrfToken.getToken())
				.param("name", "Duplicate Test Student")
				.param("email", email)
				.param("rollNumber", rollNumber)
				.param("departmentId", department.getId().toString())
				.param("academicYear", "FIRST_YEAR")
				.param("password", "correct-horse")
				.param("confirmPassword", "correct-horse"));
	}

	private CsrfToken csrfTokenFromProfile(MockHttpSession session) throws Exception {
		MvcResult profilePage = mockMvc.perform(get("/profile").session(session)).andReturn();
		return csrfToken(profilePage);
	}

	private CsrfToken csrfToken(MvcResult result) {
		CsrfToken token = (CsrfToken) result.getRequest().getAttribute(CsrfToken.class.getName());
		assertNotNull(token);
		return token;
	}

	private MockHttpSession sessionFrom(MvcResult result) {
		return (MockHttpSession) result.getRequest().getSession(false);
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

	private Department createDepartment(String name) {
		Department department = new Department();
		department.setDepartmentName(name);
		return departmentRepository.saveAndFlush(department);
	}

	private User createUser(String email, UserRole role, String name, String rollNumber,
			Department department, AcademicYear academicYear) {
		User user = new User();
		user.setName(name);
		user.setEmail(email);
		user.setPassword(passwordEncoder.encode("test-password"));
		user.setRole(role);
		user.setRollNumber(rollNumber);
		user.setDepartment(department);
		user.setAcademicYear(academicYear);
		return userRepository.saveAndFlush(user);
	}
}
