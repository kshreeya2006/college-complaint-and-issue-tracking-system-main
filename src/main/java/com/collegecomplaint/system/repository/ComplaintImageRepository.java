package com.collegecomplaint.system.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.collegecomplaint.system.entity.ComplaintImage;

public interface ComplaintImageRepository extends JpaRepository<ComplaintImage, Long> {

	Optional<ComplaintImage> findByComplaint_Id(Long complaintId);

	boolean existsByComplaint_Id(Long complaintId);
}
