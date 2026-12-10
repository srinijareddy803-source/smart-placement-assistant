package placement_assistant;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JobSkillMatchTests {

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
        JobSkillMatchService service = new JobSkillMatchService(
                studentRepository, resumeRepository, jobRepository, skillAnalysisService,
                requiredSkillParser, skillNameNormalizer);
        mockMvc = MockMvcBuilders.standaloneSetup(new JobSkillMatchController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void usesPythonResumeSkillsButJavaJobRequirementParser() throws Exception {
        PythonNlpResponse response = new PythonNlpResponse("1.0", "ok", "lexicon", "blank_en", java.util.List.of(
                new PythonNlpResponse.SkillMention("Spring Boot", "technical", 1, "spacy_phrase_matcher")),
                new PythonNlpResponse.ResumeSections(false, false, false, true, false));
        when(pythonNlpClient.analyze("Resume text from owned resume")).thenReturn(Optional.of(response));
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7, "Resume text from owned resume")));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12,
                "Example Systems", "Backend Developer", "Spring Boot, Java")));

        mockMvc.perform(get("/api/students/7/jobs/12/skill-match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchingSkills[0]").value("Spring Boot"))
                .andExpect(jsonPath("$.missingSkills[0]").value("Java"))
                .andExpect(jsonPath("$.matchPercentage").value(50.00));

        verify(pythonNlpClient).analyze("Resume text from owned resume");
    }

    @Test
    void normalizesJobAliasesAgainstPythonCanonicalResumeSkills() throws Exception {
        PythonNlpResponse response = new PythonNlpResponse("1.0", "ok", "lexicon", "blank_en",
                java.util.List.of(new PythonNlpResponse.SkillMention(
                        "Node.js", "technical", 1, "spacy_phrase_matcher")),
                new PythonNlpResponse.ResumeSections(false, false, false, true, false));
        when(pythonNlpClient.analyze("Fictional NodeJS resume")).thenReturn(Optional.of(response));
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7, "Fictional NodeJS resume")));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12,
                "Example Systems", "Backend Developer", "NodeJS, ReactJS")));

        mockMvc.perform(get("/api/students/7/jobs/12/skill-match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchingSkills[0]").value("Node.js"))
                .andExpect(jsonPath("$.missingSkills[0]").value("React"))
                .andExpect(jsonPath("$.matchPercentage").value(50.00));
    }

    @Test
    void returnsLatestResumeSkillMatchesAndMissingSkills() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7, "Skills\nJAVA, sql and C++")));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12,
                "Example Systems", "Backend Developer", "java, SQL; DSA / Spring Boot, SQL")));

        mockMvc.perform(get("/api/students/7/jobs/12/skill-match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(7))
                .andExpect(jsonPath("$.resumeId").value(31))
                .andExpect(jsonPath("$.jobId").value(12))
                .andExpect(jsonPath("$.jobRole").value("Backend Developer"))
                .andExpect(jsonPath("$.companyName").value("Example Systems"))
                .andExpect(jsonPath("$.matchingSkills.length()").value(2))
                .andExpect(jsonPath("$.matchingSkills[0]").value("Java"))
                .andExpect(jsonPath("$.matchingSkills[1]").value("SQL"))
                .andExpect(jsonPath("$.missingSkills.length()").value(2))
                .andExpect(jsonPath("$.missingSkills[0]").value("Data Structures and Algorithms"))
                .andExpect(jsonPath("$.missingSkills[1]").value("Spring Boot"))
                .andExpect(jsonPath("$.totalRequiredSkills").value(4))
                .andExpect(jsonPath("$.matchPercentage").value(50.00));

        verify(resumeRepository).findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7);
    }

    @Test
    void handlesInvalidIdsAndMissingStudentResumeOrJob() throws Exception {
        mockMvc.perform(get("/api/students/abc/jobs/12/skill-match"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Student ID must be a positive integer"));

        mockMvc.perform(get("/api/students/7/jobs/0/skill-match"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Job ID must be a positive integer"));

        when(studentRepository.existsById(99)).thenReturn(false);
        mockMvc.perform(get("/api/students/99/jobs/12/skill-match"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));

        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.empty());
        mockMvc.perform(get("/api/students/7/jobs/12/skill-match"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student has no uploaded resume"));

        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7, "Java")));
        when(jobRepository.findById(404)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/students/7/jobs/404/skill-match"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Job not found"));
    }

    @Test
    void rejectsResumesWithoutTextAndJobsWithoutRequirements() throws Exception {
        when(studentRepository.existsById(7)).thenReturn(true);
        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7, " ")));

        mockMvc.perform(get("/api/students/7/jobs/12/skill-match"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Latest resume has no extracted text"));

        when(resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(7))
                .thenReturn(Optional.of(resume(31, 7, "Java")));
        when(jobRepository.findById(12)).thenReturn(Optional.of(job(12, "Example Systems", "Developer", " ")));

        mockMvc.perform(get("/api/students/7/jobs/12/skill-match"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Job has no required skills to compare"));
    }

    private Resume resume(int resumeId, int studentId, String extractedText) {
        Resume resume = new Resume();
        resume.setResumeId(resumeId);
        resume.setStudentId(studentId);
        resume.setFileName("resume.pdf");
        resume.setExtractedText(extractedText);
        return resume;
    }

    private Job job(int jobId, String companyName, String jobRole, String requiredSkills) {
        Job job = new Job();
        job.setJobId(jobId);
        job.setCompanyName(companyName);
        job.setJobRole(jobRole);
        job.setRequiredSkills(requiredSkills);
        return job;
    }
}
