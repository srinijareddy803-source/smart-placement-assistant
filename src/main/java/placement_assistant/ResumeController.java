package placement_assistant;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/students/{studentId}/resumes", "/api/students/{studentId}/resume"})
public class ResumeController {

    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeResponse> uploadResume(
            @PathVariable String studentId,
            @RequestPart("file") MultipartFile file) {
        ResumeResponse response = resumeService.upload(parseId(studentId, "Student"), file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<ResumeResponse> getStudentResumes(@PathVariable String studentId) {
        return resumeService.getStudentResumes(parseId(studentId, "Student"));
    }

    @GetMapping("/{resumeId}")
    public ResumeResponse getStudentResume(
            @PathVariable String studentId,
            @PathVariable String resumeId) {
        return resumeService.getStudentResume(
                parseId(studentId, "Student"), parseId(resumeId, "Resume"));
    }

    private Integer parseId(String value, String label) {
        try {
            int id = Integer.parseInt(value);
            if (id <= 0) {
                throw new IllegalArgumentException();
            }
            return id;
        } catch (IllegalArgumentException exception) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
