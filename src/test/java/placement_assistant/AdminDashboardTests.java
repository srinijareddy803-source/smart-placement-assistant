package placement_assistant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AdminDashboardTests {

    private StudentRepository studentRepository;
    private JobRepository jobRepository;
    private JobApplicationRepository applicationRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        jobRepository = mock(JobRepository.class);
        applicationRepository = mock(JobApplicationRepository.class);
        AdminDashboardService service = new AdminDashboardService(
                studentRepository, jobRepository, applicationRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminDashboardController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void listsStudentsWithoutSerializingPasswordOrResumeData() throws Exception {
        Student student = student(7);
        student.setPassword("bcrypt-hash-must-not-leak");
        when(studentRepository.findAll()).thenReturn(List.of(student));

        mockMvc.perform(get("/api/admin/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].studentId").value(7))
                .andExpect(jsonPath("$[0].fullName").value("Student Example"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].extractedText").doesNotExist());
    }

    @Test
    void returnsNotFoundForUnknownStudentDetails() throws Exception {
        when(studentRepository.findById(900)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/admin/students/900"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));
    }

    @Test
    void filtersApplicationsByCompanyRoleAndCanonicalStatus() throws Exception {
        when(applicationRepository.findAllForAdmin("Example", "Engineer", "Interview"))
                .thenReturn(List.of(new AdminApplicationResponse(
                        4, 7, "Student Example", 12, "Example Systems", "Backend Engineer",
                        java.time.LocalDateTime.parse("2026-05-03T10:15:00"), "Interview")));

        mockMvc.perform(get("/api/admin/applications")
                        .param("company", " Example ").param("role", "Engineer").param("status", "interview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].companyName").value("Example Systems"))
                .andExpect(jsonPath("$[0].jobRole").value("Backend Engineer"))
                .andExpect(jsonPath("$[0].status").value("Interview"))
                .andExpect(jsonPath("$[0].studentName").value("Student Example"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].resumeText").doesNotExist());
    }

    @Test
    void returnsRequestedDashboardStatisticsIncludingZeroStatusCounts() throws Exception {
        when(studentRepository.count()).thenReturn(11L);
        when(jobRepository.count()).thenReturn(6L);
        when(jobRepository.countByJobTypeIgnoreCase("IT")).thenReturn(4L);
        when(jobRepository.countByJobTypeIgnoreCase("Core")).thenReturn(2L);
        when(applicationRepository.count()).thenReturn(8L);
        when(applicationRepository.countByStatusIgnoreCase("Applied")).thenReturn(3L);
        when(applicationRepository.countByStatusIgnoreCase("Shortlisted")).thenReturn(2L);
        when(applicationRepository.countByStatusIgnoreCase("Interview")).thenReturn(1L);
        when(applicationRepository.countByStatusIgnoreCase("Selected")).thenReturn(1L);
        when(applicationRepository.countByStatusIgnoreCase("Rejected")).thenReturn(1L);

        mockMvc.perform(get("/api/admin/dashboard/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStudents").value(11))
                .andExpect(jsonPath("$.totalJobs").value(6))
                .andExpect(jsonPath("$.itJobs").value(4))
                .andExpect(jsonPath("$.coreJobs").value(2))
                .andExpect(jsonPath("$.totalApplications").value(8))
                .andExpect(jsonPath("$.applicationsByStatus.Applied").value(3))
                .andExpect(jsonPath("$.applicationsByStatus.Rejected").value(1));
    }

    @Test
    void rejectsUnknownApplicationStatusFilter() throws Exception {
        mockMvc.perform(get("/api/admin/applications").param("status", "Pending"))
                .andExpect(status().isBadRequest());
    }

    private Student student(int id) {
        Student student = new Student();
        student.setStudentId(id);
        student.setFullName("Student Example");
        student.setEmail("student@example.com");
        student.setDegree("Computer Science");
        student.setGraduationYear(2027);
        return student;
    }
}
