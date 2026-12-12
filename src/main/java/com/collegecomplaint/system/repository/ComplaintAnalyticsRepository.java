package com.collegecomplaint.system.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.collegecomplaint.system.entity.Complaint;
import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.ComplaintStatus;
import com.collegecomplaint.system.entity.ResolutionResponse;

public interface ComplaintAnalyticsRepository extends Repository<Complaint, Long> {

	@Query("""
			select complaint.status as status, count(complaint) as complaintCount
			from Complaint complaint
			where complaint.createdAt >= :startInclusive
				and complaint.createdAt <= :endInclusive
			group by complaint.status
			""")
	List<StatusCount> countByStatusInCreatedAtRange(
			@Param("startInclusive") LocalDateTime startInclusive,
			@Param("endInclusive") LocalDateTime endInclusive);

	@Query("""
			select complaint.finalCategory as category, count(complaint) as complaintCount
			from Complaint complaint
			where complaint.createdAt >= :startInclusive
				and complaint.createdAt <= :endInclusive
			group by complaint.finalCategory
			""")
	List<CategoryCount> countByCategoryInCreatedAtRange(
			@Param("startInclusive") LocalDateTime startInclusive,
			@Param("endInclusive") LocalDateTime endInclusive);

	@Query("""
			select year(complaint.createdAt) as complaintYear,
				month(complaint.createdAt) as complaintMonth,
				count(complaint) as complaintCount
			from Complaint complaint
			where complaint.createdAt >= :startInclusive
				and complaint.createdAt <= :endInclusive
			group by year(complaint.createdAt), month(complaint.createdAt)
			order by year(complaint.createdAt), month(complaint.createdAt)
			""")
	List<MonthlyCount> countBySubmissionMonthInCreatedAtRange(
			@Param("startInclusive") LocalDateTime startInclusive,
			@Param("endInclusive") LocalDateTime endInclusive);

	@Query("""
			select department.id as departmentId,
				department.departmentName as departmentName,
				count(complaint) as complaintCount
			from Complaint complaint
			left join complaint.assignedDepartment department
			where complaint.createdAt >= :startInclusive
				and complaint.createdAt <= :endInclusive
			group by department.id, department.departmentName
			order by department.departmentName
			""")
	List<DepartmentCount> countByAssignedDepartmentInCreatedAtRange(
			@Param("startInclusive") LocalDateTime startInclusive,
			@Param("endInclusive") LocalDateTime endInclusive);

	@Query("""
			select feedback.response as response, count(feedback) as feedbackCount
			from ComplaintResolutionFeedback feedback
			where feedback.complaint.createdAt >= :startInclusive
				and feedback.complaint.createdAt <= :endInclusive
			group by feedback.response
			""")
	List<FeedbackResponseCount> countByResponseForComplaintCreatedAtRange(
			@Param("startInclusive") LocalDateTime startInclusive,
			@Param("endInclusive") LocalDateTime endInclusive);

	interface StatusCount {
		ComplaintStatus getStatus();

		Long getComplaintCount();
	}

	interface CategoryCount {
		ComplaintCategory getCategory();

		Long getComplaintCount();
	}

	interface MonthlyCount {
		Integer getComplaintYear();

		Integer getComplaintMonth();

		Long getComplaintCount();
	}

	interface DepartmentCount {
		Long getDepartmentId();

		String getDepartmentName();

		Long getComplaintCount();
	}

	interface FeedbackResponseCount {
		ResolutionResponse getResponse();

		Long getFeedbackCount();
	}
}
