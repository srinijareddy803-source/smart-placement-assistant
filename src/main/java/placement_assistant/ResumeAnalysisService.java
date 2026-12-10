package placement_assistant;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ResumeAnalysisService {

    private static final String SCORING_CRITERIA =
            "Heuristic score (not an industry-standard or AI-generated score): "
                    + "five section headings (Education, Experience, Projects, Skills, Certifications) earn 10 points each; "
                    + "skill points equal identified supported skills / 16 x 50; total is capped at 100. "
                    + "Section points are awarded only when a recognized heading appears on its own line. "
                    + "Skill matches are case-insensitive whole terms from the supported skill list.";

    private final StudentRepository studentRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeSkillAnalysisService skillAnalysisService;
    private final ResumeScoreCalculator scoreCalculator;

    public ResumeAnalysisService(
            StudentRepository studentRepository,
            ResumeRepository resumeRepository,
            ResumeSkillAnalysisService skillAnalysisService,
            ResumeScoreCalculator scoreCalculator) {
        this.studentRepository = studentRepository;
        this.resumeRepository = resumeRepository;
        this.skillAnalysisService = skillAnalysisService;
        this.scoreCalculator = scoreCalculator;
    }

    public ResumeAnalysisResponse analyze(Integer studentId, Integer resumeId) {
        validateId(studentId, "Student");
        validateId(resumeId, "Resume");
        if (!studentRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }

        Resume resume = resumeRepository.findByResumeIdAndStudentId(resumeId, studentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Resume not found for this student"));
        String text = resume.getExtractedText();
        if (text == null || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Resume has no extracted text to analyze");
        }

        ResumeSkillAnalysis analysis = skillAnalysisService.analyze(text);
        List<String> skills = analysis.skills();
        ResumeScoreCalculator.ScoreResult score = scoreCalculator.calculate(text, skills.size(), analysis.sections());
        resume.setResumeScore(score.totalScore());
        resumeRepository.save(resume);

        List<String> detectedSections = score.sectionPoints().entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .map(Map.Entry::getKey)
                .toList();
        return new ResumeAnalysisResponse(
                resume.getResumeId(),
                resume.getStudentId(),
                skills,
                detectedSections,
                score.totalScore(),
                score.sectionScore(),
                score.skillScore(),
                score.sectionPoints(),
                SCORING_CRITERIA);
    }

    private void validateId(Integer id, String label) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
