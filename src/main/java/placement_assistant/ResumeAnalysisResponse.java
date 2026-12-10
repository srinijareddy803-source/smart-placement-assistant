package placement_assistant;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record ResumeAnalysisResponse(
        Integer resumeId,
        Integer studentId,
        List<String> identifiedSkills,
        List<String> detectedSections,
        BigDecimal resumeScore,
        BigDecimal sectionScore,
        BigDecimal skillScore,
        Map<String, Integer> sectionPoints,
        String scoringCriteria) { }
