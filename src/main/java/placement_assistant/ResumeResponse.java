package placement_assistant;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ResumeResponse(
        Integer resumeId,
        Integer studentId,
        String fileName,
        BigDecimal resumeScore,
        LocalDateTime uploadedAt) {

    public static ResumeResponse from(Resume resume) {
        return new ResumeResponse(
                resume.getResumeId(),
                resume.getStudentId(),
                resume.getFileName(),
                resume.getResumeScore(),
                resume.getUploadedAt());
    }
}
