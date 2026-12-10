package placement_assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JobRecommendationService {

    private final StudentRepository studentRepository;
    private final ResumeRepository resumeRepository;
    private final JobRepository jobRepository;
    private final JobSkillMatchService jobSkillMatchService;

    public JobRecommendationService(
            StudentRepository studentRepository,
            ResumeRepository resumeRepository,
            JobRepository jobRepository,
            JobSkillMatchService jobSkillMatchService) {
        this.studentRepository = studentRepository;
        this.resumeRepository = resumeRepository;
        this.jobRepository = jobRepository;
        this.jobSkillMatchService = jobSkillMatchService;
    }

    public JobRecommendationResponse recommendForStudent(Integer studentId) {
        return recommendForStudent(studentId, null);
    }

    public JobRecommendationResponse recommendForStudent(Integer studentId, BigDecimal cgpa) {
        if (studentId == null || studentId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student ID must be a positive integer");
        }
        if (cgpa != null && (cgpa.compareTo(BigDecimal.ZERO) < 0 || cgpa.compareTo(new BigDecimal("10.0")) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CGPA must be between 0.0 and 10.0");
        }
        if (!studentRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }

        Resume latestResume = resumeRepository.findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student has no uploaded resume"));
        if (latestResume.getExtractedText() == null || latestResume.getExtractedText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Latest resume has no extracted text");
        }

        List<JobRecommendationItem> itRecommendations = new ArrayList<>();
        List<JobRecommendationItem> coreRecommendations = new ArrayList<>();
        int skippedWithoutRequirements = 0;
        int skippedWithUnsupportedType = 0;
        int skippedForCgpa = 0;
        int skippedWithoutMatchingSkills = 0;
        List<String> resumeSkills = jobSkillMatchService.extractResumeSkills(latestResume.getExtractedText());

        for (Job job : jobRepository.findAll()) {
            String canonicalType = canonicalJobType(job.getJobType());
            if (canonicalType == null) {
                skippedWithUnsupportedType++;
                continue;
            }

            var match = jobSkillMatchService.matchResumeToJob(latestResume, job, resumeSkills);
            if (match.isEmpty()) {
                skippedWithoutRequirements++;
                continue;
            }
            if (match.get().matchingSkills().isEmpty()) {
                skippedWithoutMatchingSkills++;
                continue;
            }
            BigDecimal minimumCgpa = job.getMinimumCgpa();
            if (minimumCgpa != null && (cgpa == null || cgpa.compareTo(minimumCgpa) < 0)) {
                skippedForCgpa++;
                continue;
            }

            JobRecommendationItem recommendation = JobRecommendationItem.from(
                    match.get(), canonicalType, minimumCgpa, cgpa);
            if ("IT".equals(canonicalType)) {
                itRecommendations.add(recommendation);
            } else {
                coreRecommendations.add(recommendation);
            }
        }

        Comparator<JobRecommendationItem> sortByBestMatch = recommendationOrder();
        itRecommendations.sort(sortByBestMatch);
        coreRecommendations.sort(sortByBestMatch);

        return new JobRecommendationResponse(
                studentId,
                latestResume.getResumeId(),
                List.copyOf(itRecommendations),
                List.copyOf(coreRecommendations),
                skippedWithoutRequirements,
                skippedWithUnsupportedType,
                skippedForCgpa,
                skippedWithoutMatchingSkills);
    }

    private String canonicalJobType(String jobType) {
        if (jobType == null) {
            return null;
        }
        if ("IT".equalsIgnoreCase(jobType.trim())) {
            return "IT";
        }
        if ("Core".equalsIgnoreCase(jobType.trim())) {
            return "Core";
        }
        return null;
    }

    static Comparator<JobRecommendationItem> recommendationOrder() {
        return Comparator.comparing(JobRecommendationItem::matchPercentage, Comparator.reverseOrder())
                .thenComparing(Comparator.comparingInt(
                        (JobRecommendationItem item) -> item.matchingSkills().size()).reversed())
                .thenComparingInt(item -> item.missingSkills().size())
                .thenComparing(JobRecommendationItem::jobId, Comparator.nullsLast(Comparator.naturalOrder()));
    }
}
