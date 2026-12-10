package placement_assistant;

import java.math.BigDecimal;
import java.util.List;

public record JobSkillMatchResponse(
        Integer studentId,
        Integer resumeId,
        Integer jobId,
        String jobRole,
        String companyName,
        List<String> matchingSkills,
        List<String> missingSkills,
        int totalRequiredSkills,
        BigDecimal matchPercentage) { }
