package placement_assistant;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobRepository jobRepository;
    private final JobApplicationRepository applicationRepository;

    public JobController(JobRepository jobRepository, JobApplicationRepository applicationRepository) {
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
    }

    @PostMapping
    public ResponseEntity<JobResponse> createJob(@Valid @RequestBody JobRequest request) {
        Job job = applyRequest(new Job(), request);
        Job savedJob = jobRepository.save(job);
        URI location = URI.create("/api/jobs/" + savedJob.getJobId());
        return ResponseEntity.created(location).body(JobResponse.from(savedJob));
    }

    @GetMapping
    public List<JobResponse> getAllJobs() {
        return jobRepository.findAll().stream().map(JobResponse::from).toList();
    }

    @GetMapping("/{id}")
    public JobResponse getJobById(@PathVariable String id) {
        return JobResponse.from(findJob(parseId(id)));
    }

    @PutMapping("/{id}")
    public JobResponse updateJob(@PathVariable String id, @Valid @RequestBody JobRequest request) {
        Job existingJob = findJob(parseId(id));
        Job updatedJob = applyRequest(existingJob, request);
        return JobResponse.from(jobRepository.save(updatedJob));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteJob(@PathVariable String id) {
        Job job = findJob(parseId(id));
        if (applicationRepository.existsByJobId(job.getJobId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cannot delete a job that has student applications");
        }
        jobRepository.delete(job);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/type/{jobType}")
    public List<JobResponse> getJobsByType(@PathVariable String jobType) {
        String canonicalType = canonicalJobType(jobType);
        return jobRepository.findByJobTypeIgnoreCase(canonicalType)
                .stream().map(JobResponse::from).toList();
    }

    @GetMapping("/search")
    public List<JobResponse> searchJobs(@RequestParam String keyword) {
        if (keyword.isBlank()) {
            throw badRequest("Search keyword must not be blank");
        }
        String searchTerm = keyword.trim();
        return jobRepository
                .findByCompanyNameContainingIgnoreCaseOrJobRoleContainingIgnoreCase(searchTerm, searchTerm)
                .stream().map(JobResponse::from).toList();
    }

    private Job applyRequest(Job job, JobRequest request) {
        job.setCompanyName(request.getCompanyName().trim());
        job.setJobRole(request.getJobRole().trim());
        job.setJobDescription(request.getJobDescription());
        job.setRequiredSkills(request.getRequiredSkills());
        job.setLocation(trimToNull(request.getLocation()));
        job.setJobType(canonicalJobType(request.getJobType()));
        job.setMinimumCgpa(request.getMinimumCgpa());
        job.setApplicationLink(trimToNull(request.getApplicationLink()));
        return job;
    }

    private Job findJob(Integer id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
    }

    private Integer parseId(String value) {
        try {
            int id = Integer.parseInt(value);
            if (id <= 0) {
                throw badRequest("Job ID must be a positive integer");
            }
            return id;
        } catch (NumberFormatException exception) {
            throw badRequest("Job ID must be a positive integer");
        }
    }

    private String canonicalJobType(String value) {
        if (value == null) {
            throw badRequest("Job type must be IT or Core");
        }
        if ("IT".equalsIgnoreCase(value)) {
            return "IT";
        }
        if ("Core".equalsIgnoreCase(value)) {
            return "Core";
        }
        throw badRequest("Job type must be IT or Core");
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
