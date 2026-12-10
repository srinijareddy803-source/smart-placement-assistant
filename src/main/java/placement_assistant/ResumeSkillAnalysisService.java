package placement_assistant;

import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class ResumeSkillAnalysisService {
    private final PythonNlpClient pythonNlpClient;
    private final ResumeSkillExtractor javaFallback;
    private final ResumeScoreCalculator scoreCalculator;

    public ResumeSkillAnalysisService(
            PythonNlpClient pythonNlpClient,
            ResumeSkillExtractor javaFallback,
            ResumeScoreCalculator scoreCalculator) {
        this.pythonNlpClient = pythonNlpClient;
        this.javaFallback = javaFallback;
        this.scoreCalculator = scoreCalculator;
    }

    public ResumeSkillAnalysis analyze(String resumeText) {
        var pythonResult = pythonNlpClient.analyze(resumeText);
        if (pythonResult.isPresent()) {
            PythonNlpResponse response = pythonResult.get();
            List<String> skills = response.identified_skills().stream()
                    .map(PythonNlpResponse.SkillMention::name)
                    .distinct()
                    .toList();
            return new ResumeSkillAnalysis(skills, response.sections(), ResumeSkillAnalysis.Source.PYTHON);
        }

        var javaScore = scoreCalculator.calculate(resumeText, 0);
        PythonNlpResponse.ResumeSections sections = new PythonNlpResponse.ResumeSections(
                javaScore.sectionPoints().getOrDefault("Education", 0) > 0,
                javaScore.sectionPoints().getOrDefault("Experience", 0) > 0,
                javaScore.sectionPoints().getOrDefault("Projects", 0) > 0,
                javaScore.sectionPoints().getOrDefault("Skills", 0) > 0,
                javaScore.sectionPoints().getOrDefault("Certifications", 0) > 0);
        return new ResumeSkillAnalysis(javaFallback.extractSkills(resumeText), sections,
                ResumeSkillAnalysis.Source.JAVA_FALLBACK);
    }
}
