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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "complaint_resolution_feedback")
public class ComplaintResolutionFeedback {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "complaint_id", nullable = false)
	private Complaint complaint;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "resolution_history_id", nullable = false, unique = true)
	private ComplaintHistory resolutionHistory;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private ResolutionResponse response;

	private LocalDateTime respondedAt;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Complaint getComplaint() {
		return complaint;
	}

	public void setComplaint(Complaint complaint) {
		this.complaint = complaint;
	}

	public ComplaintHistory getResolutionHistory() {
		return resolutionHistory;
	}

	public void setResolutionHistory(ComplaintHistory resolutionHistory) {
		this.resolutionHistory = resolutionHistory;
	}

	public ResolutionResponse getResponse() {
		return response;
	}

	public void setResponse(ResolutionResponse response) {
		this.response = response;
	}

	public LocalDateTime getRespondedAt() {
		return respondedAt;
	}

	public void setRespondedAt(LocalDateTime respondedAt) {
		this.respondedAt = respondedAt;
	}
}
