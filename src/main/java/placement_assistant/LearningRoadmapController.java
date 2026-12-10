package placement_assistant;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/students/{studentId}/resumes/{resumeId}/jobs/{jobId}/learning-roadmap")
public class LearningRoadmapController {

    private final LearningRoadmapService learningRoadmapService;

    public LearningRoadmapController(LearningRoadmapService learningRoadmapService) {
        this.learningRoadmapService = learningRoadmapService;
    }

    @GetMapping
    public LearningRoadmapResponse getRoadmap(
            @PathVariable String studentId,
            @PathVariable String resumeId,
            @PathVariable String jobId) {
        return learningRoadmapService.createRoadmap(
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
