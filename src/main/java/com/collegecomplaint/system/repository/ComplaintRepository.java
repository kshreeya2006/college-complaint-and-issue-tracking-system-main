package com.collegecomplaint.system.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintStatus;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

	List<Complaint> findAllBySubmittedByIdOrderByCreatedAtDesc(Long submittedById);

	Optional<Complaint> findByIdAndSubmittedById(Long id, Long submittedById);

	List<Complaint> findAllByOrderByCreatedAtDesc();

	long countBySubmittedById(Long submittedById);

	long countBySubmittedByIdAndStatusIn(Long submittedById, Collection<ComplaintStatus> statuses);

	long countBySubmittedByIdAndStatus(Long submittedById, ComplaintStatus status);

	long countByStatus(ComplaintStatus status);
}
