package com.collegecomplaint.system.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintStatus;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Complaint c where c.id = :complaintId")
	Optional<Complaint> findByIdForUpdate(@Param("complaintId") Long complaintId);

	List<Complaint> findAllBySubmittedByIdOrderByCreatedAtDesc(Long submittedById);

	Optional<Complaint> findByIdAndSubmittedById(Long id, Long submittedById);

	List<Complaint> findAllByOrderByCreatedAtDesc();

	List<Complaint> findAllByFinalCategoryAndStatusInOrderByIdAsc(
			ComplaintCategory finalCategory, Collection<ComplaintStatus> statuses);

	long countBySubmittedById(Long submittedById);

	long countBySubmittedByIdAndStatusIn(Long submittedById, Collection<ComplaintStatus> statuses);

	long countBySubmittedByIdAndStatus(Long submittedById, ComplaintStatus status);

	long countByStatus(ComplaintStatus status);
}
