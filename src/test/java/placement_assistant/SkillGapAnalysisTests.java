package placement_assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class SkillGapAnalysisTests {

    private StudentRepository studentRepository;
    private ResumeRepository resumeRepository;
    private JobSkillMatchService jobSkillMatchService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        jobSkillMatchService = mock(JobSkillMatchService.class);
        SkillGapAnalysisService service = new SkillGapAnalysisService(
                studentRepository, resumeRepository, jobSkillMatchService);
        mockMvc = MockMvcBuilders.standaloneSetup(new SkillGapAnalysisController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void returnsExistingMissingAndPrioritizedSkillsWithCoverageAndGap() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findByResumeIdAndStudentId(31, 7))
                .thenReturn(Optional.of(resume(31, 7)));
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7)));
        when(jobSkillMatchService.matchLatestResume(7, 12)).thenReturn(
                new JobSkillMatchResponse(
                        7, 31, 12, "Backend Developer", "Example Systems",
                        List.of("Java", "SQL"), List.of("DSA", "Python", "Scala"), 5, new BigDecimal("40.00")));

        mockMvc.perform(get("/api/students/7/resumes/31/jobs/12/skill-gap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(7))
                .andExpect(jsonPath("$.resumeId").value(31))
                .andExpect(jsonPath("$.jobId").value(12))
                .andExpect(jsonPath("$.companyName").value("Example Systems"))
                .andExpect(jsonPath("$.jobRole").value("Backend Developer"))
                .andExpect(jsonPath("$.existingSkills[0]").value("Java"))
                .andExpect(jsonPath("$.existingSkills[1]").value("SQL"))
                .andExpect(jsonPath("$.missingSkills[0]").value("DSA"))
                .andExpect(jsonPath("$.skillCoveragePercentage").value(40.00))
                .andExpect(jsonPath("$.skillGapPercentage").value(60.00))
                .andExpect(jsonPath("$.strengthsSummary").value("Existing required skills: Java, SQL."))
                .andExpect(jsonPath("$.missingSkillsSummary").value("Missing required skills: DSA, Python, Scala."))
                .andExpect(jsonPath("$.prioritizedMissingSkills[0].skill").value("DSA"))
                .andExpect(jsonPath("$.prioritizedMissingSkills[0].priorityRank").value(1))
                .andExpect(jsonPath("$.prioritizedMissingSkills[0].priority").value("High"))
                .andExpect(jsonPath("$.prioritizedMissingSkills[0].suggestion").value(
                        "Study DSA fundamentals, complete a small hands-on project using it, and add the project to your resume with measurable results."))
                .andExpect(jsonPath("$.prioritizedMissingSkills[1].priority").value("Medium"))
                .andExpect(jsonPath("$.prioritizedMissingSkills[2].priority").value("Low"))
                .andExpect(jsonPath("$.prioritizationMethod").value(org.hamcrest.Matchers.containsString("required_skills field")));

        verify(jobSkillMatchService).matchLatestResume(7, 12);
    }

    @Test
    void validatesStudentResumeAndJobIds() throws Exception {
        mockMvc.perform(get("/api/students/x/resumes/31/jobs/12/skill-gap"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Student ID must be a positive integer"));

        mockMvc.perform(get("/api/students/7/resumes/0/jobs/12/skill-gap"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Resume ID must be a positive integer"));

        mockMvc.perform(get("/api/students/7/resumes/31/jobs/nope/skill-gap"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Job ID must be a positive integer"));
    }

    @Test
    void missingStudentResumeJobAndNonLatestResumeReturnErrors() throws Exception {
        when(studentRepository.existsById(404)).thenReturn(false);
        mockMvc.perform(get("/api/students/404/resumes/31/jobs/12/skill-gap"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));

        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findByResumeIdAndStudentId(404, 7)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/students/7/resumes/404/jobs/12/skill-gap"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Resume not found for this student"));

        when(resumeRepository.findByResumeIdAndStudentId(30, 7)).thenReturn(Optional.of(resume(30, 7)));
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7)));
        mockMvc.perform(get("/api/students/7/resumes/30/jobs/12/skill-gap"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Resume ID is not the student's latest uploaded resume"));

        when(resumeRepository.findByResumeIdAndStudentId(31, 7)).thenReturn(Optional.of(resume(31, 7)));
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7)));
        when(jobSkillMatchService.matchLatestResume(7, 404))
                .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Job not found"));
        mockMvc.perform(get("/api/students/7/resumes/31/jobs/404/skill-gap"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Job not found"));
    }

    @Test
    void fullCoverageReturnsZeroGap() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findByResumeIdAndStudentId(31, 7)).thenReturn(Optional.of(resume(31, 7)));
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7)));
        when(jobSkillMatchService.matchLatestResume(7, 12)).thenReturn(
                new JobSkillMatchResponse(7, 31, 12, "Developer", "Example", List.of("Java"),
                        List.of(), 1, new BigDecimal("100.00")));

        mockMvc.perform(get("/api/students/7/resumes/31/jobs/12/skill-gap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skillCoveragePercentage").value(100.00))
                .andExpect(jsonPath("$.skillGapPercentage").value(0.00))
                .andExpect(jsonPath("$.prioritizedMissingSkills.length()").value(0))
                .andExpect(jsonPath("$.missingSkillsSummary").value("No required skills are missing."));
    }

    @Test
    void skillGapUsesPythonExtractedResumeSkillsThroughExistingMatchFlow() {
        JobRepository jobRepository = mock(JobRepository.class);
        ResumeSkillExtractor javaExtractor = new ResumeSkillExtractor();
        PythonNlpClient pythonClient = mock(PythonNlpClient.class);
        when(pythonClient.analyze("Private fictional resume text")).thenReturn(Optional.of(
                new PythonNlpResponse("1.0", "ok", "lexicon", "blank_en", List.of(
                        new PythonNlpResponse.SkillMention("Spring Boot", "technical", 1, "spacy_phrase_matcher")),
                        new PythonNlpResponse.ResumeSections(false, false, false, true, false))));
        ResumeSkillAnalysisService analysisProvider = new ResumeSkillAnalysisService(
                pythonClient, javaExtractor, new ResumeScoreCalculator());
        SkillNameNormalizer normalizer = new SkillNameNormalizer();
        JobSkillMatchService integratedMatcher = new JobSkillMatchService(
                studentRepository, resumeRepository, jobRepository, analysisProvider,
                new JobRequiredSkillParser(javaExtractor, normalizer), normalizer);
        SkillGapAnalysisService integratedGapService = new SkillGapAnalysisService(
                studentRepository, resumeRepository, integratedMatcher);
        Resume latestResume = resume(31, 7);
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findByResumeIdAndStudentId(31, 7)).thenReturn(Optional.of(latestResume));
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(latestResume));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12,
                "Example Systems", "Backend Developer", "Spring Boot, Java")));

        SkillGapAnalysisResponse result = integratedGapService.analyze(7, 31, 12);

        assertEquals(List.of("Spring Boot"), result.existingSkills());
        assertEquals(List.of("Java"), result.missingSkills());
        assertEquals(new BigDecimal("50.00"), result.skillCoveragePercentage());
        verify(pythonClient).analyze("Private fictional resume text");
    }

    private Resume resume(int resumeId, int studentId) {
        Resume resume = new Resume();
        resume.setResumeId(resumeId);
        resume.setStudentId(studentId);
        resume.setFileName("resume.pdf");
        resume.setExtractedText("Private fictional resume text");
        return resume;
    }

    private Job job(int id, String company, String role, String requirements) {
        Job job = new Job();
        job.setJobId(id);
        job.setCompanyName(company);
        job.setJobRole(role);
        job.setRequiredSkills(requirements);
        return job;
    }
}
