package placement_assistant;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;
import java.util.Comparator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JobRecommendationTests {

    private StudentRepository studentRepository;
    private ResumeRepository resumeRepository;
    private JobRepository jobRepository;
    private PythonNlpClient pythonNlpClient;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        jobRepository = mock(JobRepository.class);

        ResumeSkillExtractor skillExtractor = new ResumeSkillExtractor();
        SkillNameNormalizer skillNameNormalizer = new SkillNameNormalizer();
        ResumeScoreCalculator scoreCalculator = new ResumeScoreCalculator();
        pythonNlpClient = mock(PythonNlpClient.class);
        when(pythonNlpClient.analyze(anyString())).thenReturn(Optional.empty());
        ResumeSkillAnalysisService skillAnalysisService = new ResumeSkillAnalysisService(
                pythonNlpClient, skillExtractor, scoreCalculator);
        JobRequiredSkillParser requiredSkillParser = new JobRequiredSkillParser(skillExtractor, skillNameNormalizer);
        JobSkillMatchService matchService = new JobSkillMatchService(
                studentRepository, resumeRepository, jobRepository, skillAnalysisService,
                requiredSkillParser, skillNameNormalizer);
        JobRecommendationService recommendationService = new JobRecommendationService(
                studentRepository, resumeRepository, jobRepository, matchService);
        mockMvc = MockMvcBuilders.standaloneSetup(new JobRecommendationController(recommendationService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void recommendationsReusePythonResumeSkillsAcrossJobs() throws Exception {
        PythonNlpResponse response = new PythonNlpResponse("1.0", "ok", "lexicon", "blank_en", List.of(
                new PythonNlpResponse.SkillMention("Spring Boot", "technical", 1, "spacy_phrase_matcher")),
                new PythonNlpResponse.ResumeSections(false, false, false, true, false));
        when(pythonNlpClient.analyze("Fictional extracted resume")).thenReturn(Optional.of(response));
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(24, 7, "Fictional extracted resume")));
        when(jobRepository.findAll()).thenReturn(List.of(
                job(10, "IT One", "Backend Developer", "IT", "Spring Boot"),
                job(11, "IT Two", "Java Developer", "IT", "Java")));

        mockMvc.perform(get("/api/students/7/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itRecommendations[0].jobId").value(10))
                .andExpect(jsonPath("$.itRecommendations[0].matchPercentage").value(100.00))
                .andExpect(jsonPath("$.itRecommendations.length()").value(1))
                .andExpect(jsonPath("$.jobsSkippedWithoutMatchingSkills").value(1))
                .andExpect(jsonPath("$.itRecommendations[0].recommendationExplanation").value(
                        org.hamcrest.Matchers.containsString("Matched skills: Spring Boot.")));

        verify(pythonNlpClient, times(1)).analyze("Fictional extracted resume");
    }

    @Test
    void recommendationsUseLatestResumeGroupByTypeAndSortByPercentage() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(24, 7, "Java SQL Python Communication Skills")));
        when(jobRepository.findAll()).thenReturn(List.of(
                job(10, "IT One", "Backend Developer", "IT", "Java, SQL"),
                job(11, "IT Two", "Junior Developer", "it", "Java, DSA"),
                job(12, "Core One", "Controls Engineer", "Core", "SQL, Python, DSA"),
                job(13, "Core Two", "Embedded Engineer", "CORE", "Embedded C, RTOS"),
                job(14, "No Requirements", "Unspecified", "IT", " "),
                job(15, "Unknown Category", "Consultant", "Other", "Java")));

        mockMvc.perform(get("/api/students/7/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(7))
                .andExpect(jsonPath("$.resumeId").value(24))
                .andExpect(jsonPath("$.itRecommendations.length()").value(2))
                .andExpect(jsonPath("$.itRecommendations[0].jobId").value(10))
                .andExpect(jsonPath("$.itRecommendations[0].matchPercentage").value(100.00))
                .andExpect(jsonPath("$.itRecommendations[1].jobId").value(11))
                .andExpect(jsonPath("$.itRecommendations[1].matchPercentage").value(50.00))
                .andExpect(jsonPath("$.coreRecommendations.length()").value(1))
                .andExpect(jsonPath("$.coreRecommendations[0].jobId").value(12))
                .andExpect(jsonPath("$.coreRecommendations[0].matchPercentage").value(66.67))
                .andExpect(jsonPath("$.jobsSkippedWithoutValidRequirements").value(1))
                .andExpect(jsonPath("$.jobsSkippedWithUnsupportedType").value(1))
                .andExpect(jsonPath("$.jobsSkippedWithoutMatchingSkills").value(1));

        verify(resumeRepository).findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7);
        verify(jobRepository).findAll();
    }

    @Test
    void cgpaFiltersThresholdJobsAtMissingBelowEqualAndAboveBoundaries() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(24, 7, "Java SQL")));
        when(jobRepository.findAll()).thenReturn(List.of(
                job(1, "No threshold", "Developer", "IT", "Java, SQL"),
                jobWithCgpa(2, "Threshold", "Developer", "IT", "Java, SQL", "7.50"),
                jobWithCgpa(3, "Higher threshold", "Developer", "IT", "Java", "8.00")));

        mockMvc.perform(get("/api/students/7/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itRecommendations.length()").value(1))
                .andExpect(jsonPath("$.itRecommendations[0].jobId").value(1))
                .andExpect(jsonPath("$.jobsSkippedForCgpa").value(2))
                .andExpect(jsonPath("$.itRecommendations[0].eligibilityExplanation")
                        .value("No minimum CGPA is set for this job."));

        mockMvc.perform(get("/api/students/7/recommendations").param("cgpa", "7.49"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itRecommendations.length()").value(1))
                .andExpect(jsonPath("$.jobsSkippedForCgpa").value(2));

        mockMvc.perform(get("/api/students/7/recommendations").param("cgpa", "7.50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itRecommendations.length()").value(2))
                .andExpect(jsonPath("$.itRecommendations[1].jobId").value(2))
                .andExpect(jsonPath("$.itRecommendations[1].eligibilityExplanation")
                        .value("Your CGPA of 7.5 meets the minimum of 7.5."))
                .andExpect(jsonPath("$.jobsSkippedForCgpa").value(1));

        mockMvc.perform(get("/api/students/7/recommendations").param("cgpa", "8.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itRecommendations.length()").value(3))
                .andExpect(jsonPath("$.jobsSkippedForCgpa").value(0));
    }

    @Test
    void rejectsCgpaOutsideZeroToTen() throws Exception {
        mockMvc.perform(get("/api/students/7/recommendations").param("cgpa", "-0.01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("CGPA must be between 0.0 and 10.0"));
        mockMvc.perform(get("/api/students/7/recommendations").param("cgpa", "10.01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("CGPA must be between 0.0 and 10.0"));
    }

    @Test
    void rankingUsesPercentageMatchedCountMissingCountThenStableJobId() {
        Comparator<JobRecommendationItem> order = JobRecommendationService.recommendationOrder();
        JobRecommendationItem highCoverage = item(9, "90.00", 1, 0);
        JobRecommendationItem moreMatched = item(8, "80.00", 3, 2);
        JobRecommendationItem fewerMissing = item(7, "80.00", 3, 1);
        JobRecommendationItem lowerIdTie = item(2, "80.00", 2, 2);
        JobRecommendationItem higherIdTie = item(5, "80.00", 2, 2);

        List<JobRecommendationItem> sorted = java.util.stream.Stream.of(
                        higherIdTie, lowerIdTie, moreMatched, highCoverage, fewerMissing)
                .sorted(order).toList();
        assertEquals(List.of(9, 7, 8, 2, 5), sorted.stream().map(JobRecommendationItem::jobId).toList());
    }

    @Test
    void invalidStudentIdAndMissingStudentOrResumeReturnErrors() throws Exception {
        mockMvc.perform(get("/api/students/bad/recommendations"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Student ID must be a positive integer"));

        when(studentRepository.existsById(404)).thenReturn(false);
        mockMvc.perform(get("/api/students/404/recommendations"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));

        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.empty());
        mockMvc.perform(get("/api/students/7/recommendations"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student has no uploaded resume"));
    }

    @Test
    void latestResumeWithoutExtractedTextIsRejected() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(24, 7, " ")));

        mockMvc.perform(get("/api/students/7/recommendations"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Latest resume has no extracted text"));

        verifyNoInteractions(jobRepository);
    }

    private Resume resume(int resumeId, int studentId, String text) {
        Resume resume = new Resume();
        resume.setResumeId(resumeId);
        resume.setStudentId(studentId);
        resume.setFileName("resume.pdf");
        resume.setExtractedText(text);
        return resume;
    }

    private Job job(int id, String company, String role, String type, String requiredSkills) {
        Job job = new Job();
        job.setJobId(id);
        job.setCompanyName(company);
        job.setJobRole(role);
        job.setJobType(type);
        job.setRequiredSkills(requiredSkills);
        return job;
    }

    private Job jobWithCgpa(int id, String company, String role, String type, String requiredSkills, String cgpa) {
        Job job = job(id, company, role, type, requiredSkills);
        job.setMinimumCgpa(new BigDecimal(cgpa));
        return job;
    }

    private JobRecommendationItem item(int id, String percentage, int matchedCount, int missingCount) {
        return new JobRecommendationItem(id, "Company", "Role", "IT",
                java.util.Collections.nCopies(matchedCount, "matched"),
                java.util.Collections.nCopies(missingCount, "missing"), new BigDecimal(percentage),
                null, "Eligible", "Reason");
    }
}
