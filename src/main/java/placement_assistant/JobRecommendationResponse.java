package placement_assistant;

import java.util.List;

public record JobRecommendationResponse(
        Integer studentId,
        Integer resumeId,
        List<JobRecommendationItem> itRecommendations,
        List<JobRecommendationItem> coreRecommendations,
        int jobsSkippedWithoutValidRequirements,
        int jobsSkippedWithUnsupportedType,
        int jobsSkippedForCgpa,
        int jobsSkippedWithoutMatchingSkills) { }
