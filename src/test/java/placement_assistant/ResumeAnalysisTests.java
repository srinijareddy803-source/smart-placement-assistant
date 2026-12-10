package placement_assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

class ResumeAnalysisTests {

    private final ResumeSkillExtractor skillExtractor = new ResumeSkillExtractor();
    private final ResumeScoreCalculator scoreCalculator = new ResumeScoreCalculator();

    private StudentRepository studentRepository;
    private ResumeRepository resumeRepository;
    private ResumeAnalysisService analysisService;
    private PythonNlpClient pythonNlpClient;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        pythonNlpClient = mock(PythonNlpClient.class);
        when(pythonNlpClient.analyze(anyString())).thenReturn(Optional.empty());
        ResumeSkillAnalysisService skillAnalysisService = new ResumeSkillAnalysisService(
                pythonNlpClient, skillExtractor, scoreCalculator);
        analysisService = new ResumeAnalysisService(
                studentRepository, resumeRepository, skillAnalysisService, scoreCalculator);
        mockMvc = MockMvcBuilders.standaloneSetup(new ResumeAnalysisController(analysisService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void extractsSupportedSkillsCaseInsensitivelyWithoutPartialWordMatches() {
        String text = "JAVA JavaScript C C++ SQL html CSS oop DSA Embedded-C "
                + "microcontroller RTOS matlab Communication Skills Problem-Solving "
                + "JavaScripted OOPer communication problem-solvingness C#";

        assertEquals(List.of(
                "Java", "C++", "C", "SQL", "HTML", "CSS", "JavaScript", "OOP", "DSA",
                "Embedded C", "Microcontrollers", "RTOS", "MATLAB", "Communication Skills", "Problem Solving"),
                skillExtractor.extractSkills(text));
        assertEquals(List.of(), skillExtractor.extractSkills(""));
    }

    @Test
    void scoreExplainsSectionAndSkillPointsAndCapsAtOneHundred() {
        String allSections = "Education\nExperience\nProjects\nSkills\nCertifications\n";

        var fullScore = scoreCalculator.calculate(allSections, ResumeSkillExtractor.supportedSkillCount());
        assertEquals(new BigDecimal("50.00"), fullScore.sectionScore());
        assertEquals(new BigDecimal("50.00"), fullScore.skillScore());
        assertEquals(new BigDecimal("100.00"), fullScore.totalScore());
        assertEquals(5, fullScore.sectionPoints().size());

        var partialScore = scoreCalculator.calculate("Education\nSkills\n", 2);
        assertEquals(new BigDecimal("20.00"), partialScore.sectionScore());
        assertEquals(new BigDecimal("6.25"), partialScore.skillScore());
        assertEquals(new BigDecimal("26.25"), partialScore.totalScore());
        assertTrue(partialScore.sectionPoints().get("Projects") == 0);

        var manyPythonSkills = scoreCalculator.calculate("", 50,
                new PythonNlpResponse.ResumeSections(true, true, true, true, true));
        assertEquals(new BigDecimal("100.00"), manyPythonSkills.totalScore());
    }

    @Test
    void analyzeEndpointReturnsSkillsScoreCriteriaAndPersistsScore() throws Exception {
        when(studentRepository.existsById(5)).thenReturn(true);
        Resume resume = resume(23, 5, "Skills\nJava, SQL and problem solving");
        when(resumeRepository.findByResumeIdAndStudentId(23, 5)).thenReturn(Optional.of(resume));
        when(resumeRepository.save(any(Resume.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/students/5/resumes/23/analyze"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identifiedSkills[0]").value("Java"))
                .andExpect(jsonPath("$.identifiedSkills[1]").value("SQL"))
                .andExpect(jsonPath("$.identifiedSkills[2]").value("Problem Solving"))
                .andExpect(jsonPath("$.detectedSections[0]").value("Skills"))
                .andExpect(jsonPath("$.resumeScore").value(19.38))
                .andExpect(jsonPath("$.sectionScore").value(10.00))
                .andExpect(jsonPath("$.skillScore").value(9.38))
                .andExpect(jsonPath("$.sectionPoints.Education").value(0))
                .andExpect(jsonPath("$.scoringCriteria").value(org.hamcrest.Matchers.containsString("not an industry-standard or AI-generated score")));

        assertEquals(new BigDecimal("19.38"), resume.getResumeScore());
        verify(resumeRepository).save(resume);
        verify(pythonNlpClient).analyze("Skills\nJava, SQL and problem solving");
    }

    @Test
    void analyzeEndpointRejectsMalformedIdsMissingRecordsAndEmptyText() throws Exception {
        mockMvc.perform(post("/api/students/nope/resumes/23/analyze"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Student ID must be a positive integer"));

        when(studentRepository.existsById(404)).thenReturn(false);
        mockMvc.perform(post("/api/students/404/resumes/23/analyze"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));

        when(studentRepository.existsById(5)).thenReturn(true);
        when(resumeRepository.findByResumeIdAndStudentId(404, 5)).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/students/5/resumes/404/analyze"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Resume not found for this student"));

        when(resumeRepository.findByResumeIdAndStudentId(24, 5))
                .thenReturn(Optional.of(resume(24, 5, "  ")));
        mockMvc.perform(post("/api/students/5/resumes/24/analyze"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Resume has no extracted text to analyze"));

        verifyNoInteractions(pythonNlpClient);
    }

    private Resume resume(int resumeId, int studentId, String text) {
        Resume resume = new Resume();
        resume.setResumeId(resumeId);
        resume.setStudentId(studentId);
        resume.setFileName("resume.pdf");
        resume.setExtractedText(text);
        return resume;
    }
}
