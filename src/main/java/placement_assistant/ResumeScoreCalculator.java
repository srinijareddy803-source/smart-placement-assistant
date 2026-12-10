package placement_assistant;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class ResumeScoreCalculator {

    private static final int POINTS_PER_SECTION = 10;
    private static final BigDecimal MAX_SKILL_POINTS = new BigDecimal("50.00");
    private static final List<SectionRule> SECTION_RULES = List.of(
            new SectionRule("Education", Pattern.compile("(?im)^\\s*(?:\\d+[.)]?\\s*)?(?:education|academic qualifications?|academic background)\\s*:?\\s*$")),
            new SectionRule("Experience", Pattern.compile("(?im)^\\s*(?:\\d+[.)]?\\s*)?(?:work experience|professional experience|employment history|experience|internships?)\\s*:?\\s*$")),
            new SectionRule("Projects", Pattern.compile("(?im)^\\s*(?:\\d+[.)]?\\s*)?(?:academic projects|personal projects|projects?)\\s*:?\\s*$")),
            new SectionRule("Skills", Pattern.compile("(?im)^\\s*(?:\\d+[.)]?\\s*)?(?:technical skills|core skills|skills)\\s*:?\\s*$")),
            new SectionRule("Certifications", Pattern.compile("(?im)^\\s*(?:\\d+[.)]?\\s*)?(?:certifications?|certificates?|licenses and certifications)\\s*:?\\s*$"))
    );

    public ScoreResult calculate(String resumeText, int skillCount) {
        return calculate(resumeText, skillCount, null);
    }

    public ScoreResult calculate(
            String resumeText, int skillCount, PythonNlpResponse.ResumeSections detectedSections) {
        Map<String, Integer> sectionPoints = new LinkedHashMap<>();
        int sectionScore = 0;
        for (SectionRule section : SECTION_RULES) {
            boolean present = detectedSections == null
                    ? section.headingPattern().matcher(resumeText).find()
                    : sectionDetected(section.name(), detectedSections);
            int points = present ? POINTS_PER_SECTION : 0;
            sectionPoints.put(section.name(), points);
            sectionScore += points;
        }

        int boundedSkillCount = Math.min(Math.max(skillCount, 0), ResumeSkillExtractor.supportedSkillCount());
        BigDecimal skillScore = MAX_SKILL_POINTS
                .multiply(BigDecimal.valueOf(boundedSkillCount))
                .divide(BigDecimal.valueOf(ResumeSkillExtractor.supportedSkillCount()), 2, RoundingMode.HALF_UP);
        BigDecimal sectionScoreDecimal = BigDecimal.valueOf(sectionScore).setScale(2);
        BigDecimal totalScore = sectionScoreDecimal.add(skillScore).setScale(2);
        return new ScoreResult(sectionPoints, sectionScoreDecimal, skillScore, totalScore);
    }

    private boolean sectionDetected(String name, PythonNlpResponse.ResumeSections sections) {
        return switch (name) {
            case "Education" -> sections.education();
            case "Experience" -> sections.experience();
            case "Projects" -> sections.projects();
            case "Skills" -> sections.technical_skills();
            case "Certifications" -> sections.certifications();
            default -> false;
        };
    }

    public record ScoreResult(
            Map<String, Integer> sectionPoints,
            BigDecimal sectionScore,
            BigDecimal skillScore,
            BigDecimal totalScore) { }

    private record SectionRule(String name, Pattern headingPattern) { }
}
