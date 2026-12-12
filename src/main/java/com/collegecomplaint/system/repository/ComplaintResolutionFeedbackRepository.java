package com.collegecomplaint.system.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.collegecomplaint.system.entity.ComplaintResolutionFeedback;
import com.collegecomplaint.system.entity.ComplaintStatus;

public interface ComplaintResolutionFeedbackRepository
		extends JpaRepository<ComplaintResolutionFeedback, Long> {

	@EntityGraph(attributePaths = "resolutionHistory")
	List<ComplaintResolutionFeedback> findAllByComplaint_IdOrderByResolutionHistory_ChangedAtAsc(
			Long complaintId);

	Optional<ComplaintResolutionFeedback> findByResolutionHistory_Id(Long resolutionHistoryId);

	@Query("""
			select f from ComplaintResolutionFeedback f
			where f.complaint.submittedBy.id = :studentId
				and f.complaint.status = :status
			order by f.complaint.id asc, f.resolutionHistory.id desc
			""")
	List<ComplaintResolutionFeedback> findForStudentComplaintsInStatus(
			@Param("studentId") Long studentId, @Param("status") ComplaintStatus status);
}
