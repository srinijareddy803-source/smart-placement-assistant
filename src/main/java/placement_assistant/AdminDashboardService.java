package placement_assistant;

import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminDashboardService {

    private static final List<String> APPLICATION_STATUSES =
            List.of("Applied", "Shortlisted", "Interview", "Selected", "Rejected");

    private final StudentRepository studentRepository;
    private final JobRepository jobRepository;
    private final JobApplicationRepository applicationRepository;

    public AdminDashboardService(
            StudentRepository studentRepository,
            JobRepository jobRepository,
            JobApplicationRepository applicationRepository) {
        this.studentRepository = studentRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
    }

    public List<StudentResponse> listStudents() {
        return studentRepository.findAll().stream().map(StudentResponse::from).toList();
    }

    public StudentResponse studentDetails(Integer studentId) {
        validateId(studentId, "Student");
        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        return StudentResponse.from(student);
    }

    public List<AdminApplicationResponse> listApplications(String company, String role, String status) {
        String normalizedStatus = status == null || status.isBlank() ? null : normalizeStatus(status);
        return applicationRepository.findAllForAdmin(normalizeFilter(company), normalizeFilter(role), normalizedStatus);
    }

    public AdminDashboardStatsResponse statistics() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        APPLICATION_STATUSES.forEach(status -> byStatus.put(status, applicationRepository.countByStatusIgnoreCase(status)));
        return new AdminDashboardStatsResponse(
                studentRepository.count(),
                jobRepository.count(),
                jobRepository.countByJobTypeIgnoreCase("IT"),
                jobRepository.countByJobTypeIgnoreCase("Core"),
                applicationRepository.count(),
                Collections.unmodifiableMap(byStatus));
    }

    private String normalizeStatus(String status) {
        String trimmed = status.trim();
        return APPLICATION_STATUSES.stream()
                .filter(known -> known.toLowerCase(Locale.ROOT).equals(trimmed.toLowerCase(Locale.ROOT)))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Status must be Applied, Shortlisted, Interview, Selected, or Rejected"));
    }

    private String normalizeFilter(String filter) {
        return filter == null || filter.isBlank() ? null : filter.trim();
    }

    private void validateId(Integer id, String label) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
