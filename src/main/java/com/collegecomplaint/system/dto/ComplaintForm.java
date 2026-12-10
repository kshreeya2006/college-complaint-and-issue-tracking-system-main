package com.collegecomplaint.system.dto;

import com.collegecomplaint.system.entity.ComplaintCategory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ComplaintForm {

	@NotBlank(message = "A title is required.")
	@Size(max = 200, message = "Title must be 200 characters or fewer.")
	private String title;

	@NotBlank(message = "A description is required.")
	@Size(max = 5000, message = "Description must be 5000 characters or fewer.")
	private String description;

	@NotNull(message = "Select a complaint category.")
	private ComplaintCategory category;

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public ComplaintCategory getCategory() {
		return category;
	}

	public void setCategory(ComplaintCategory category) {
		this.category = category;
	}
}
