package placement_assistant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JobControllerTests {

    private JobRepository jobRepository;
    private JobApplicationRepository applicationRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jobRepository = mock(JobRepository.class);
        applicationRepository = mock(JobApplicationRepository.class);
        JobController controller = new JobController(jobRepository, applicationRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void createJobReturnsCreatedAndMappedJob() throws Exception {
        when(jobRepository.save(any(Job.class))).thenAnswer(invocation -> {
            Job saved = invocation.getArgument(0);
            saved.setJobId(12);
            return saved;
        });

        mockMvc.perform(post("/api/jobs")
                        .contentType("application/json")
                        .content(validJobJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobId").value(12))
                .andExpect(jsonPath("$.companyName").value("Example Systems"))
                .andExpect(jsonPath("$.jobType").value("IT"))
                .andExpect(jsonPath("$.minimumCgpa").value(7.5));
    }

    @Test
    void createJobRejectsMissingRequiredFieldsAndUnsupportedType() throws Exception {
        String invalid = """
                {"companyName":" ","jobRole":"Developer","jobType":"Finance"}
                """;

        mockMvc.perform(post("/api/jobs")
                        .contentType("application/json")
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors.companyName").exists())
                .andExpect(jsonPath("$.fieldErrors.jobType").exists());

        verify(jobRepository, never()).save(any(Job.class));
    }

    @Test
    void getJobsReturnsResponseDtos() throws Exception {
        when(jobRepository.findAll()).thenReturn(List.of(job(12, "Example Systems", "Developer", "IT")));

        mockMvc.perform(get("/api/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobId").value(12))
                .andExpect(jsonPath("$[0].companyName").value("Example Systems"));
    }

    @Test
    void getByIdReturnsNotFoundAndMalformedIdsReturnBadRequest() throws Exception {
        when(jobRepository.findById(999)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/jobs/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Job not found"));

        mockMvc.perform(get("/api/jobs/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Job ID must be a positive integer"));
    }

    @Test
    void updateAndDeleteOperateOnExistingJob() throws Exception {
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12, "Old Company", "Old Role", "Core")));
        when(applicationRepository.existsByJobId(12)).thenReturn(false);
        when(jobRepository.save(any(Job.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/jobs/12")
                        .contentType("application/json")
                        .content(validJobJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Example Systems"));

        mockMvc.perform(delete("/api/jobs/12"))
                .andExpect(status().isNoContent());
        verify(jobRepository).delete(any(Job.class));
    }

    @Test
    void deleteRejectsJobsWithExistingApplications() throws Exception {
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12, "Example Systems", "Developer", "IT")));
        when(applicationRepository.existsByJobId(12)).thenReturn(true);

        mockMvc.perform(delete("/api/jobs/12"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot delete a job that has student applications"));
        verify(jobRepository, never()).delete(any(Job.class));
    }

    @Test
    void filterAndSearchUseRepositoryQueries() throws Exception {
        when(jobRepository.findByJobTypeIgnoreCase("Core"))
                .thenReturn(List.of(job(8, "Core Motors", "Mechanical Engineer", "Core")));
        when(jobRepository.findByCompanyNameContainingIgnoreCaseOrJobRoleContainingIgnoreCase("Mechanical", "Mechanical"))
                .thenReturn(List.of(job(8, "Core Motors", "Mechanical Engineer", "Core")));

        mockMvc.perform(get("/api/jobs/type/core"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobType").value("Core"));

        mockMvc.perform(get("/api/jobs/search").param("keyword", "Mechanical"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobRole").value("Mechanical Engineer"));
    }

    @Test
    void rejectsUnknownCategoryAndBlankSearchTerm() throws Exception {
        mockMvc.perform(get("/api/jobs/type/Other"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Job type must be IT or Core"));

        mockMvc.perform(get("/api/jobs/search").param("keyword", "  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Search keyword must not be blank"));
    }

    private String validJobJson() {
        return """
                {
                  "companyName": "Example Systems",
                  "jobRole": "Backend Developer",
                  "jobDescription": "Build APIs",
                  "requiredSkills": "Java, Spring Boot",
                  "location": "Bengaluru",
                  "jobType": "IT",
                  "minimumCgpa": 7.50,
                  "applicationLink": "https://example.com/careers"
                }
                """;
    }

    private Job job(int id, String company, String role, String type) {
        Job job = new Job();
        job.setJobId(id);
        job.setCompanyName(company);
        job.setJobRole(role);
        job.setJobType(type);
        job.setMinimumCgpa(new BigDecimal("7.50"));
        return job;
    }
}
