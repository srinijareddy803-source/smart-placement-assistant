package placement_assistant;

import java.util.List;

public record LearningRoadmapResponse(
        Integer studentId,
        Integer resumeId,
        Integer jobId,
        String jobRole,
        String methodology,
        List<String> matchedSkills,
        List<SkillPlan> skills,
        List<WeekPlan> weeklyPlan,
        int totalEstimatedDurationWeeks) {

    public record SkillPlan(
            String skill,
            String priority,
            List<String> learningObjectives,
            List<String> suggestedStudyActivities,
            int estimatedDurationWeeks,
            String miniProjectOrExercise) { }

    public record WeekPlan(int weekNumber, List<String> focusSkills, List<String> activities) { }
}
