package placement_assistant;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Integer> {

    boolean existsByStudentIdAndJobId(Integer studentId, Integer jobId);

    boolean existsByJobId(Integer jobId);

    long countByStatusIgnoreCase(String status);

    @Query("""
            select new placement_assistant.AdminApplicationResponse(
                a.applicationId, a.studentId, s.fullName, a.jobId, j.companyName,
                j.jobRole, a.applicationDate, a.status)
            from JobApplication a, Student s, Job j
            where s.studentId = a.studentId and j.jobId = a.jobId
              and (:company is null or lower(j.companyName) like lower(concat('%', :company, '%')))
              and (:role is null or lower(j.jobRole) like lower(concat('%', :role, '%')))
              and (:status is null or lower(a.status) = lower(:status))
            order by a.applicationDate desc, a.applicationId desc
            """)
    List<AdminApplicationResponse> findAllForAdmin(
            @Param("company") String company,
            @Param("role") String role,
            @Param("status") String status);

    List<JobApplication> findAllByStudentIdOrderByApplicationDateDescApplicationIdDesc(Integer studentId);

    List<JobApplication> findAllByStudentIdAndStatusIgnoreCaseOrderByApplicationDateDescApplicationIdDesc(
            Integer studentId, String status);

    Optional<JobApplication> findByApplicationIdAndStudentId(Integer applicationId, Integer studentId);
}
