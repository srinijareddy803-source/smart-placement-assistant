package placement_assistant;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/students/{studentId}/recommendations")
public class JobRecommendationController {

    private final JobRecommendationService recommendationService;

    public JobRecommendationController(JobRecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping
    public JobRecommendationResponse getRecommendations(
            @PathVariable String studentId,
            @RequestParam(required = false) BigDecimal cgpa) {
        return recommendationService.recommendForStudent(parseId(studentId), cgpa);
    }

    private Integer parseId(String value) {
        try {
            int id = Integer.parseInt(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student ID must be a positive integer");
        }
    }
}
