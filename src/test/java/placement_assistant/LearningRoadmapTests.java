package placement_assistant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class LearningRoadmapTests {

    private SkillGapAnalysisService skillGapAnalysisService;
    private LearningRoadmapService learningRoadmapService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        skillGapAnalysisService = mock(SkillGapAnalysisService.class);
        learningRoadmapService = new LearningRoadmapService(skillGapAnalysisService);
        mockMvc = MockMvcBuilders.standaloneSetup(new LearningRoadmapController(learningRoadmapService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void createsOrderedWeekByWeekRuleBasedRoadmapAndShowsMatchedSkills() throws Exception {
        when(skillGapAnalysisService.analyze(7, 31, 12)).thenReturn(gapAnalysis());

        mockMvc.perform(get("/api/students/7/resumes/31/jobs/12/learning-roadmap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.methodology").value(org.hamcrest.Matchers.containsString("Rule-based")))
                .andExpect(jsonPath("$.methodology").value(org.hamcrest.Matchers.containsString("no AI-generated content")))
                .andExpect(jsonPath("$.matchedSkills[0]").value("Java"))
                .andExpect(jsonPath("$.skills[0].skill").value("DSA"))
                .andExpect(jsonPath("$.skills[0].priority").value("High"))
                .andExpect(jsonPath("$.skills[0].estimatedDurationWeeks").value(2))
                .andExpect(jsonPath("$.skills[0].learningObjectives.length()").value(2))
                .andExpect(jsonPath("$.skills[0].suggestedStudyActivities.length()").value(2))
                .andExpect(jsonPath("$.skills[0].miniProjectOrExercise").exists())
                .andExpect(jsonPath("$.skills[1].skill").value("Python"))
                .andExpect(jsonPath("$.skills[1].priority").value("Medium"))
                .andExpect(jsonPath("$.weeklyPlan.length()").value(3))
                .andExpect(jsonPath("$.weeklyPlan[0].weekNumber").value(1))
                .andExpect(jsonPath("$.weeklyPlan[1].weekNumber").value(2))
                .andExpect(jsonPath("$.weeklyPlan[2].focusSkills[0]").value("Python"))
                .andExpect(jsonPath("$.totalEstimatedDurationWeeks").value(3));

        verify(skillGapAnalysisService).analyze(7, 31, 12);
    }

    @Test
    void validatesStudentResumeAndJobIds() throws Exception {
        mockMvc.perform(get("/api/students/no/resumes/31/jobs/12/learning-roadmap"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/students/7/resumes/0/jobs/12/learning-roadmap"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/students/7/resumes/31/jobs/no/learning-roadmap"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void propagatesStudentResumeAndJobErrorsFromSkillGapAnalysis() throws Exception {
        when(skillGapAnalysisService.analyze(99, 31, 12)).thenThrow(
                new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Student not found"));
        mockMvc.perform(get("/api/students/99/resumes/31/jobs/12/learning-roadmap"))
                .andExpect(status().isNotFound());

        when(skillGapAnalysisService.analyze(7, 99, 12)).thenThrow(
                new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Resume not found for this student"));
        mockMvc.perform(get("/api/students/7/resumes/99/jobs/12/learning-roadmap"))
                .andExpect(status().isNotFound());

        when(skillGapAnalysisService.analyze(7, 31, 99)).thenThrow(
                new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Job not found"));
        mockMvc.perform(get("/api/students/7/resumes/31/jobs/99/learning-roadmap"))
                .andExpect(status().isNotFound());
    }

    private SkillGapAnalysisResponse gapAnalysis() {
        return new SkillGapAnalysisResponse(
                7, 31, 12, "Example Systems", "Backend Developer",
                List.of("Java"), List.of("DSA", "Python"), new BigDecimal("33.33"),
                new BigDecimal("66.67"), 3, "Existing required skills: Java.",
                "Missing required skills: DSA, Python.",
                List.of(new MissingSkillPriority("DSA", "High", 1, "Practice DSA"),
                        new MissingSkillPriority("Python", "Medium", 2, "Practice Python")),
                "Priority rule");
    }
}
