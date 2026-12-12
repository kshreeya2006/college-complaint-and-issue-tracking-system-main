package com.collegecomplaint.system.dto;

import org.springframework.web.multipart.MultipartFile;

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

	private Long duplicateCandidateId;

	private MultipartFile image;

	private String stagedImageToken;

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

	public Long getDuplicateCandidateId() {
		return duplicateCandidateId;
	}

	public void setDuplicateCandidateId(Long duplicateCandidateId) {
		this.duplicateCandidateId = duplicateCandidateId;
	}

	public MultipartFile getImage() {
		return image;
	}

	public void setImage(MultipartFile image) {
		this.image = image;
	}

	public String getStagedImageToken() {
		return stagedImageToken;
	}

	public void setStagedImageToken(String stagedImageToken) {
		this.stagedImageToken = stagedImageToken;
	}
}
