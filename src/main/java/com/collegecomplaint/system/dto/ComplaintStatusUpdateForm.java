package com.collegecomplaint.system.dto;

import com.collegecomplaint.system.entity.ComplaintStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ComplaintStatusUpdateForm {

	@NotNull(message = "Select a status.")
	private ComplaintStatus status;

	@Size(max = 2000, message = "Remarks must be 2000 characters or fewer.")
	private String remarks;

	public ComplaintStatus getStatus() {
		return status;
	}

	public void setStatus(ComplaintStatus status) {
		this.status = status;
	}

	public String getRemarks() {
		return remarks;
	}

	public void setRemarks(String remarks) {
		this.remarks = remarks;
	}
}
