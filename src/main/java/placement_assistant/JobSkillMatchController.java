package placement_assistant;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/students/{studentId}/jobs/{jobId}/skill-match")
public class JobSkillMatchController {

    private final JobSkillMatchService matchService;

    public JobSkillMatchController(JobSkillMatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    public JobSkillMatchResponse matchLatestResume(
            @PathVariable String studentId,
            @PathVariable String jobId) {
        return matchService.matchLatestResume(parseId(studentId, "Student"), parseId(jobId, "Job"));
    }

    private Integer parseId(String value, String label) {
        try {
            int id = Integer.parseInt(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
