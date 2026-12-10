package placement_assistant;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JobSkillMatchService {

    private final StudentRepository studentRepository;
    private final ResumeRepository resumeRepository;
    private final JobRepository jobRepository;
    private final ResumeSkillAnalysisService resumeSkillAnalysisService;
    private final JobRequiredSkillParser jobRequiredSkillParser;
    private final SkillNameNormalizer skillNameNormalizer;

    public JobSkillMatchService(
            StudentRepository studentRepository,
            ResumeRepository resumeRepository,
            JobRepository jobRepository,
            ResumeSkillAnalysisService resumeSkillAnalysisService,
            JobRequiredSkillParser jobRequiredSkillParser,
            SkillNameNormalizer skillNameNormalizer) {
        this.studentRepository = studentRepository;
        this.resumeRepository = resumeRepository;
        this.jobRepository = jobRepository;
        this.resumeSkillAnalysisService = resumeSkillAnalysisService;
        this.jobRequiredSkillParser = jobRequiredSkillParser;
        this.skillNameNormalizer = skillNameNormalizer;
    }

    public JobSkillMatchResponse matchLatestResume(Integer studentId, Integer jobId) {
        validateId(studentId, "Student");
        validateId(jobId, "Job");
        if (!studentRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }

        Resume resume = resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student has no uploaded resume"));
        if (resume.getExtractedText() == null || resume.getExtractedText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Latest resume has no extracted text");
        }

        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
        List<String> extractedSkills = extractResumeSkills(resume.getExtractedText());
        return matchResumeToJob(resume, job, extractedSkills)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY, "Job has no required skills to compare"));
    }

    public Optional<JobSkillMatchResponse> matchResumeToJob(Resume resume, Job job) {
        if (resume.getExtractedText() == null || resume.getExtractedText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Latest resume has no extracted text");
        }

        List<String> requiredSkills = jobRequiredSkillParser.parse(job.getRequiredSkills());
        if (requiredSkills.isEmpty()) {
            return Optional.empty();
        }

        return matchResumeToJob(resume, job, extractResumeSkills(resume.getExtractedText()));
    }

    public List<String> extractResumeSkills(String resumeText) {
        return resumeSkillAnalysisService.analyze(resumeText).skills();
    }

    public Optional<JobSkillMatchResponse> matchResumeToJob(Resume resume, Job job, List<String> studentSkills) {
        if (resume.getExtractedText() == null || resume.getExtractedText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Latest resume has no extracted text");
        }
        List<String> requiredSkills = jobRequiredSkillParser.parse(job.getRequiredSkills());
        if (requiredSkills.isEmpty()) {
            return Optional.empty();
        }
        Set<String> studentSkillKeys = studentSkills.stream()
                .map(skillNameNormalizer::comparisonKey)
                .collect(java.util.stream.Collectors.toCollection(HashSet::new));

        List<String> matchingSkills = new ArrayList<>();
        List<String> missingSkills = new ArrayList<>();
        for (String requiredSkill : requiredSkills) {
            if (studentSkillKeys.contains(skillNameNormalizer.comparisonKey(requiredSkill))) {
                matchingSkills.add(requiredSkill);
            } else {
                missingSkills.add(requiredSkill);
            }
        }

        BigDecimal percentage = BigDecimal.valueOf(matchingSkills.size())
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(requiredSkills.size()), 2, RoundingMode.HALF_UP);

        return Optional.of(new JobSkillMatchResponse(
                resume.getStudentId(),
                resume.getResumeId(),
                job.getJobId(),
                job.getJobRole(),
                job.getCompanyName(),
                List.copyOf(matchingSkills),
                List.copyOf(missingSkills),
                requiredSkills.size(),
                percentage));
    }

    private void validateId(Integer id, String label) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }
}
