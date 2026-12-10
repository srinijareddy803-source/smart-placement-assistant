package placement_assistant;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/students/{studentId}/resumes/{resumeId}/jobs/{jobId}/skill-gap")
public class SkillGapAnalysisController {

    private final SkillGapAnalysisService skillGapAnalysisService;

    public SkillGapAnalysisController(SkillGapAnalysisService skillGapAnalysisService) {
        this.skillGapAnalysisService = skillGapAnalysisService;
    }

    @GetMapping
    public SkillGapAnalysisResponse analyzeSkillGap(
            @PathVariable String studentId,
            @PathVariable String resumeId,
            @PathVariable String jobId) {
        return skillGapAnalysisService.analyze(
                parseId(studentId, "Student"),
                parseId(resumeId, "Resume"),
                parseId(jobId, "Job"));
    }

    private Integer parseId(String value, String label) {
        try {
            int id = Integer.parseInt(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
