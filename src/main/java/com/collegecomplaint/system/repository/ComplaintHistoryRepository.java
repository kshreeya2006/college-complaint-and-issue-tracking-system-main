package com.collegecomplaint.system.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.collegecomplaint.system.entity.ComplaintHistory;

public interface ComplaintHistoryRepository extends JpaRepository<ComplaintHistory, Long> {

	List<ComplaintHistory> findByComplaint_IdOrderByChangedAtAsc(Long complaintId);
}
