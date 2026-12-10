package placement_assistant;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/students/{studentId}/applications")
public class JobApplicationController {

    private final JobApplicationService applicationService;

    public JobApplicationController(JobApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping
    public ResponseEntity<JobApplicationResponse> apply(
            @PathVariable String studentId,
            @Valid @RequestBody ApplyRequest request) {
        Integer id = parseId(studentId, "Student");
        JobApplicationResponse response = applicationService.apply(id, request.jobId());
        return ResponseEntity.created(URI.create("/api/students/" + id + "/applications/" + response.applicationId()))
                .body(response);
    }

    @GetMapping
    public List<JobApplicationResponse> list(
            @PathVariable String studentId,
            @RequestParam(required = false) String status) {
        return applicationService.list(parseId(studentId, "Student"), status);
    }

    @PatchMapping("/{applicationId}/status")
    public JobApplicationResponse updateStatus(
            @PathVariable String studentId,
            @PathVariable String applicationId,
            @Valid @RequestBody UpdateStatusRequest request) {
        return applicationService.updateStatus(
                parseId(studentId, "Student"), parseId(applicationId, "Application"), request.status());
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

    public record ApplyRequest(@NotNull Integer jobId) { }
    public record UpdateStatusRequest(@NotNull String status) { }
}
