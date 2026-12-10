package placement_assistant;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JobApplicationService {

    private static final List<String> STATUSES = List.of("Applied", "Shortlisted", "Interview", "Selected", "Rejected");

    private final StudentRepository studentRepository;
    private final JobRepository jobRepository;
    private final JobApplicationRepository applicationRepository;

    public JobApplicationService(
            StudentRepository studentRepository,
            JobRepository jobRepository,
            JobApplicationRepository applicationRepository) {
        this.studentRepository = studentRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
    }

    public JobApplicationResponse apply(Integer studentId, Integer jobId) {
        validateId(studentId, "Student");
        validateId(jobId, "Job");
        Student student = findStudent(studentId);
        Job job = findJob(jobId);
        if (applicationRepository.existsByStudentIdAndJobId(studentId, jobId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student has already applied for this job");
        }

        JobApplication application = new JobApplication();
        application.setStudentId(student.getStudentId());
        application.setJobId(job.getJobId());
        application.setApplicationDate(LocalDateTime.now());
        application.setStatus("Applied");
        try {
            return JobApplicationResponse.from(applicationRepository.save(application), job);
        } catch (DataIntegrityViolationException exception) {
            // The existing student/job unique constraint also protects simultaneous requests.
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Student has already applied for this job", exception);
        }
    }

    public List<JobApplicationResponse> list(Integer studentId, String status) {
        validateId(studentId, "Student");
        findStudent(studentId);
        String normalizedStatus = status == null || status.isBlank() ? null : canonicalStatus(status);
        List<JobApplication> applications = normalizedStatus == null
                ? applicationRepository.findAllByStudentIdOrderByApplicationDateDescApplicationIdDesc(studentId)
                : applicationRepository.findAllByStudentIdAndStatusIgnoreCaseOrderByApplicationDateDescApplicationIdDesc(
                        studentId, normalizedStatus);
        return applications.stream().map(application -> JobApplicationResponse.from(
                application, findJob(application.getJobId()))).toList();
    }

    public JobApplicationResponse updateStatus(Integer studentId, Integer applicationId, String status) {
        validateId(studentId, "Student");
        validateId(applicationId, "Application");
        findStudent(studentId);
        String normalizedStatus = canonicalStatus(status);
        JobApplication application = applicationRepository.findByApplicationIdAndStudentId(applicationId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found for this student"));
        application.setStatus(normalizedStatus);
        JobApplication saved = applicationRepository.save(application);
        return JobApplicationResponse.from(saved, findJob(saved.getJobId()));
    }

    private Student findStudent(Integer id) {
        return studentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
    }

    private Job findJob(Integer id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
    }

    private String canonicalStatus(String value) {
        if (value == null) {
            throw invalidStatus();
        }
        return STATUSES.stream().filter(status -> status.equalsIgnoreCase(value.trim())).findFirst()
                .orElseThrow(this::invalidStatus);
    }

    private ResponseStatusException invalidStatus() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Status must be Applied, Shortlisted, Interview, Selected, or Rejected");
    }

    private void validateId(Integer id, String label) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
