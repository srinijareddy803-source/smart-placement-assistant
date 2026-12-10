package placement_assistant;

import java.time.LocalDateTime;

public record JobApplicationResponse(
        Integer applicationId,
        Integer studentId,
        Integer jobId,
        String companyName,
        String jobRole,
        LocalDateTime applicationDate,
        String status) {

    public static JobApplicationResponse from(JobApplication application, Job job) {
        return new JobApplicationResponse(
                application.getApplicationId(),
                application.getStudentId(),
                application.getJobId(),
                job.getCompanyName(),
                job.getJobRole(),
                application.getApplicationDate(),
                application.getStatus());
    }
}
