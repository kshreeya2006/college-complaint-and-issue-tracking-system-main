package com.collegecomplaint.system.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.ui.ExtendedModelMap;

import com.collegecomplaint.system.dto.ComplaintForm;
import com.collegecomplaint.system.service.ComplaintService;

class StudentComplaintControllerDuplicateCancelTest {

	@Test
	void cancelReturnsToEditingWithoutSavingComplaint() {
		ComplaintService complaintService = mock(ComplaintService.class);
		StudentComplaintController controller = new StudentComplaintController(complaintService);
		ComplaintForm form = new ComplaintForm();
		form.setTitle("Library projector");
		form.setDescription("The projector is not working.");
		form.setDuplicateCandidateId(25L);
		BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(form, "complaintForm");
		Authentication authentication = mock(Authentication.class);
		ExtendedModelMap model = new ExtendedModelMap();

		String view = controller.submitComplaint(form, bindingResult, authentication, model,
				new RedirectAttributesModelMap(), "cancel");

		assertEquals("complaint-form", view);
		assertEquals("Library projector", form.getTitle());
		assertEquals("The projector is not working.", form.getDescription());
		assertNull(form.getDuplicateCandidateId());
		verifyNoInteractions(complaintService);
	}
}
