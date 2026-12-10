package placement_assistant;

import java.math.BigDecimal;
import java.util.List;

public record SkillGapAnalysisResponse(
        Integer studentId,
        Integer resumeId,
        Integer jobId,
        String companyName,
        String jobRole,
        List<String> existingSkills,
        List<String> missingSkills,
        BigDecimal skillCoveragePercentage,
        BigDecimal skillGapPercentage,
        int totalRequiredSkills,
        String strengthsSummary,
        String missingSkillsSummary,
        List<MissingSkillPriority> prioritizedMissingSkills,
        String prioritizationMethod) { }
