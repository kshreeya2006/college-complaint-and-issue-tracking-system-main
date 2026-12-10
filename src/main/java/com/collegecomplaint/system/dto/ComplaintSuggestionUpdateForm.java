package com.collegecomplaint.system.dto;

import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.UrgencyLevel;

import jakarta.validation.constraints.NotNull;

public class ComplaintSuggestionUpdateForm {

	@NotNull(message = "Select a suggested category.")
	private ComplaintCategory category;

	@NotNull(message = "Select a suggested urgency.")
	private UrgencyLevel urgency;

	@NotNull(message = "Select a suggested department.")
	private Long departmentId;

	public ComplaintCategory getCategory() {
		return category;
	}

	public void setCategory(ComplaintCategory category) {
		this.category = category;
	}

	public UrgencyLevel getUrgency() {
		return urgency;
	}

	public void setUrgency(UrgencyLevel urgency) {
		this.urgency = urgency;
	}

	public Long getDepartmentId() {
		return departmentId;
	}

	public void setDepartmentId(Long departmentId) {
		this.departmentId = departmentId;
	}
}