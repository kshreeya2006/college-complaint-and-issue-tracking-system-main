package com.collegecomplaint.system.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "complaints")
public class Complaint {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 200)
	private String title;

	@Column(nullable = false, length = 5000)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private ComplaintCategory suggestedCategory;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private ComplaintCategory finalCategory;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private UrgencyLevel suggestedUrgency;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private UrgencyLevel finalUrgency;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "suggested_department_id")
	private Department suggestedDepartment;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "assigned_department_id")
	private Department assignedDepartment;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private ComplaintStatus status = ComplaintStatus.SUBMITTED;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "submitted_by_id", nullable = false)
	private User submittedBy;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "duplicate_of_id")
	private Complaint duplicateOf;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	@PrePersist
	protected void onCreate() {
		LocalDateTime now = LocalDateTime.now();
		if (createdAt == null) {
			createdAt = now;
		}
		if (updatedAt == null) {
			updatedAt = now;
		}
		if (status == null) {
			status = ComplaintStatus.SUBMITTED;
		}
	}

	@PreUpdate
	protected void onUpdate() {
		updatedAt = LocalDateTime.now();
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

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

	public ComplaintCategory getSuggestedCategory() {
		return suggestedCategory;
	}

	public void setSuggestedCategory(ComplaintCategory suggestedCategory) {
		this.suggestedCategory = suggestedCategory;
	}

	public ComplaintCategory getFinalCategory() {
		return finalCategory;
	}

	public void setFinalCategory(ComplaintCategory finalCategory) {
		this.finalCategory = finalCategory;
	}

	public UrgencyLevel getSuggestedUrgency() {
		return suggestedUrgency;
	}

	public void setSuggestedUrgency(UrgencyLevel suggestedUrgency) {
		this.suggestedUrgency = suggestedUrgency;
	}

	public UrgencyLevel getFinalUrgency() {
		return finalUrgency;
	}

	public void setFinalUrgency(UrgencyLevel finalUrgency) {
		this.finalUrgency = finalUrgency;
	}

	public Department getSuggestedDepartment() {
		return suggestedDepartment;
	}

	public void setSuggestedDepartment(Department suggestedDepartment) {
		this.suggestedDepartment = suggestedDepartment;
	}

	public Department getAssignedDepartment() {
		return assignedDepartment;
	}

	public void setAssignedDepartment(Department assignedDepartment) {
		this.assignedDepartment = assignedDepartment;
	}

	public ComplaintStatus getStatus() {
		return status;
	}

	public void setStatus(ComplaintStatus status) {
		this.status = status;
	}

	public User getSubmittedBy() {
		return submittedBy;
	}

	public void setSubmittedBy(User submittedBy) {
		this.submittedBy = submittedBy;
	}

	public Complaint getDuplicateOf() {
		return duplicateOf;
	}

	public void setDuplicateOf(Complaint duplicateOf) {
		this.duplicateOf = duplicateOf;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(LocalDateTime updatedAt) {
		this.updatedAt = updatedAt;
	}
}
