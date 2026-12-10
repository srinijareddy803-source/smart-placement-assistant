package placement_assistant;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record JobResponse(
        Integer jobId,
        String companyName,
        String jobRole,
        String jobDescription,
        String requiredSkills,
        String location,
        String jobType,
        BigDecimal minimumCgpa,
        String applicationLink,
        LocalDateTime createdAt) {

    public static JobResponse from(Job job) {
        return new JobResponse(
                job.getJobId(),
                job.getCompanyName(),
                job.getJobRole(),
                job.getJobDescription(),
                job.getRequiredSkills(),
                job.getLocation(),
                job.getJobType(),
                job.getMinimumCgpa(),
                job.getApplicationLink(),
                job.getCreatedAt());
    }
}
