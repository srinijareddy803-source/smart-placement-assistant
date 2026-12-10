package placement_assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

@Service
public class LearningRoadmapService {

    private static final String METHODOLOGY =
            "Rule-based personalized roadmap generated from the latest resume's skill-gap analysis; no AI-generated content is used.";

    private final SkillGapAnalysisService skillGapAnalysisService;

    public LearningRoadmapService(SkillGapAnalysisService skillGapAnalysisService) {
        this.skillGapAnalysisService = skillGapAnalysisService;
    }

    public LearningRoadmapResponse createRoadmap(Integer studentId, Integer resumeId, Integer jobId) {
        SkillGapAnalysisResponse gap = skillGapAnalysisService.analyze(studentId, resumeId, jobId);
        List<MissingSkillPriority> prioritized = gap.prioritizedMissingSkills().stream()
                .sorted(Comparator.comparingInt(MissingSkillPriority::priorityRank))
                .toList();

        List<LearningRoadmapResponse.SkillPlan> skillPlans = prioritized.stream()
                .map(this::createSkillPlan)
                .toList();
        List<LearningRoadmapResponse.WeekPlan> weeks = createWeeklyPlan(skillPlans);

        return new LearningRoadmapResponse(
                gap.studentId(),
                gap.resumeId(),
                gap.jobId(),
                gap.jobRole(),
                METHODOLOGY,
                gap.existingSkills(),
                skillPlans,
                weeks,
                weeks.size());
    }

    private LearningRoadmapResponse.SkillPlan createSkillPlan(MissingSkillPriority missing) {
        int duration = "high".equals(missing.priority().toLowerCase(Locale.ROOT)) ? 2 : 1;
        return new LearningRoadmapResponse.SkillPlan(
                missing.skill(),
                missing.priority(),
                List.of(
                        "Explain the core concepts and terminology of " + missing.skill() + ".",
                        "Apply " + missing.skill() + " independently in a practical task."),
                List.of(
                        "Study a beginner guide or course module on " + missing.skill() + ".",
                        "Complete hands-on exercises and review the results against a reference solution."),
                duration,
                "Build a small " + missing.skill() + " exercise or project, document the approach, and note one measurable result.");
    }

    private List<LearningRoadmapResponse.WeekPlan> createWeeklyPlan(
            List<LearningRoadmapResponse.SkillPlan> skillPlans) {
        List<LearningRoadmapResponse.WeekPlan> weeks = new ArrayList<>();
        int weekNumber = 1;
        for (LearningRoadmapResponse.SkillPlan skill : skillPlans) {
            for (int skillWeek = 1; skillWeek <= skill.estimatedDurationWeeks(); skillWeek++) {
                String activity = skillWeek == skill.estimatedDurationWeeks()
                        ? "Complete the mini-project or exercise and review what you learned in " + skill.skill() + "."
                        : "Learn the fundamentals of " + skill.skill() + " and complete guided practice exercises.";
                weeks.add(new LearningRoadmapResponse.WeekPlan(
                        weekNumber++, List.of(skill.skill()), List.of(activity)));
            }
        }
        return List.copyOf(weeks);
    }
}
