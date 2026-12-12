package com.collegecomplaint.system.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.collegecomplaint.system.entity.ComplaintHistory;
import com.collegecomplaint.system.entity.ComplaintStatus;

public interface ComplaintHistoryRepository extends JpaRepository<ComplaintHistory, Long> {

	List<ComplaintHistory> findByComplaint_IdOrderByChangedAtAsc(Long complaintId);

	Optional<ComplaintHistory> findFirstByComplaint_IdAndNewStatusOrderByIdDesc(
			Long complaintId, ComplaintStatus newStatus);
}
