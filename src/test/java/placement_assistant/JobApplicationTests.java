package placement_assistant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class JobApplicationTests {

    private StudentRepository studentRepository;
    private JobRepository jobRepository;
    private JobApplicationRepository applicationRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        jobRepository = mock(JobRepository.class);
        applicationRepository = mock(JobApplicationRepository.class);
        JobApplicationService service = new JobApplicationService(
                studentRepository, jobRepository, applicationRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(new JobApplicationController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void successfulApplicationIsTrackedAndReturnsCreated() throws Exception {
        when(studentRepository.findById(7)).thenReturn(Optional.of(student(7)));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12)));
        when(applicationRepository.existsByStudentIdAndJobId(7, 12)).thenReturn(false);
        when(applicationRepository.save(any(JobApplication.class))).thenAnswer(invocation -> {
            JobApplication application = invocation.getArgument(0);
            application.setApplicationId(23);
            return application;
        });

        mockMvc.perform(post("/api/students/7/applications")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":12}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationId").value(23))
                .andExpect(jsonPath("$.companyName").value("Example Systems"))
                .andExpect(jsonPath("$.jobRole").value("Backend Developer"))
                .andExpect(jsonPath("$.applicationDate").value(
                        org.hamcrest.Matchers.startsWith(LocalDate.now().toString())))
                .andExpect(jsonPath("$.status").value("Applied"));
    }

    @Test
    void duplicateApplicationReturnsConflict() throws Exception {
        when(studentRepository.findById(7)).thenReturn(Optional.of(student(7)));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12)));
        when(applicationRepository.existsByStudentIdAndJobId(7, 12)).thenReturn(true);

        mockMvc.perform(post("/api/students/7/applications")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":12}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Student has already applied for this job"));
    }

    @Test
    void listsStudentApplicationsAndFiltersByStatus() throws Exception {
        when(studentRepository.findById(7)).thenReturn(Optional.of(student(7)));
        JobApplication application = application(23, 7, 12, "Interview");
        when(applicationRepository.findAllByStudentIdAndStatusIgnoreCaseOrderByApplicationDateDescApplicationIdDesc(
                7, "Interview")).thenReturn(List.of(application));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12)));

        mockMvc.perform(get("/api/students/7/applications?status=interview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].companyName").value("Example Systems"))
                .andExpect(jsonPath("$[0].jobRole").value("Backend Developer"))
                .andExpect(jsonPath("$[0].status").value("Interview"));
    }

    @Test
    void updatesStatusForStudentOwnedApplication() throws Exception {
        when(studentRepository.findById(7)).thenReturn(Optional.of(student(7)));
        JobApplication application = application(23, 7, 12, "Applied");
        when(applicationRepository.findByApplicationIdAndStudentId(23, 7)).thenReturn(Optional.of(application));
        when(applicationRepository.save(application)).thenReturn(application);
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12)));

        mockMvc.perform(patch("/api/students/7/applications/23/status")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"shortlisted\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Shortlisted"));
        verify(applicationRepository).save(application);
    }

    @Test
    void invalidIdsReturnBadRequestAndUnknownStudentOrJobReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/students/x/applications")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/students/7/applications")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":0}"))
                .andExpect(status().isBadRequest());

        when(studentRepository.findById(404)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/students/404/applications"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));

        when(studentRepository.findById(7)).thenReturn(Optional.of(student(7)));
        when(jobRepository.findById(404)).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/students/7/applications")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jobId\":404}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Job not found"));
    }

    private Student student(int id) {
        Student student = new Student();
        student.setStudentId(id);
        return student;
    }

    private Job job(int id) {
        Job job = new Job();
        job.setJobId(id);
        job.setCompanyName("Example Systems");
        job.setJobRole("Backend Developer");
        return job;
    }

    private JobApplication application(int id, int studentId, int jobId, String status) {
        JobApplication application = new JobApplication();
        application.setApplicationId(id);
        application.setStudentId(studentId);
        application.setJobId(jobId);
        application.setApplicationDate(LocalDateTime.now());
        application.setStatus(status);
        return application;
    }
}
