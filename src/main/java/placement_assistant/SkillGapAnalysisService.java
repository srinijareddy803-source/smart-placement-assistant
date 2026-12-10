package placement_assistant;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SkillGapAnalysisService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
    private static final String PRIORITIZATION_METHOD =
            "Priority follows the order in the selected job's required_skills field: the first third is High, the next third Medium, and the remainder Low.";

    private final StudentRepository studentRepository;
    private final ResumeRepository resumeRepository;
    private final JobSkillMatchService jobSkillMatchService;

    public SkillGapAnalysisService(
            StudentRepository studentRepository,
            ResumeRepository resumeRepository,
            JobSkillMatchService jobSkillMatchService) {
        this.studentRepository = studentRepository;
        this.resumeRepository = resumeRepository;
        this.jobSkillMatchService = jobSkillMatchService;
    }

    public SkillGapAnalysisResponse analyze(Integer studentId, Integer resumeId, Integer jobId) {
        validateId(studentId, "Student");
        validateId(resumeId, "Resume");
        validateId(jobId, "Job");

        if (!studentRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        Resume requestedResume = resumeRepository.findByResumeIdAndStudentId(resumeId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resume not found for this student"));
        Resume latestResume = resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student has no uploaded resume"));
        if (!latestResume.getResumeId().equals(requestedResume.getResumeId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Resume ID is not the student's latest uploaded resume");
        }

        // This shared matcher loads the selected job and applies the existing skill comparison formula.
        JobSkillMatchResponse match = jobSkillMatchService.matchLatestResume(studentId, jobId);
        if (!resumeId.equals(match.resumeId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Latest resume changed during analysis; retry the request");
        }

        List<String> missingSkills = match.missingSkills();
        List<MissingSkillPriority> prioritizedMissingSkills = IntStream.range(0, missingSkills.size())
                .mapToObj(index -> new MissingSkillPriority(
                        missingSkills.get(index),
                        priorityFor(index, missingSkills.size()),
                        index + 1,
                        suggestionFor(missingSkills.get(index))))
                .toList();
        BigDecimal skillGapPercentage = ONE_HUNDRED.subtract(match.matchPercentage());

        return new SkillGapAnalysisResponse(
                studentId,
                resumeId,
                match.jobId(),
                match.companyName(),
                match.jobRole(),
                match.matchingSkills(),
                missingSkills,
                match.matchPercentage(),
                skillGapPercentage,
                match.totalRequiredSkills(),
                summarize("Existing required skills: ", match.matchingSkills(), "No required skills on this job were found in the resume."),
                summarize("Missing required skills: ", missingSkills, "No required skills are missing."),
                prioritizedMissingSkills,
                PRIORITIZATION_METHOD);
    }

    private void validateId(Integer id, String label) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }

    private String summarize(String prefix, List<String> skills, String emptyMessage) {
        return skills.isEmpty() ? emptyMessage : prefix + String.join(", ", skills) + ".";
    }

    private String priorityFor(int index, int count) {
        if (index < (count + 2) / 3) {
            return "High";
        }
        if (index < (2 * count + 2) / 3) {
            return "Medium";
        }
        return "Low";
    }

    private String suggestionFor(String skill) {
        return "Study " + skill + " fundamentals, complete a small hands-on project using it, and add the project to your resume with measurable results.";
    }
}
