package placement_assistant;

import java.time.LocalDateTime;

public record AdminApplicationResponse(
        Integer applicationId,
        Integer studentId,
        String studentName,
        Integer jobId,
        String companyName,
        String jobRole,
        LocalDateTime applicationDate,
        String status) { }
