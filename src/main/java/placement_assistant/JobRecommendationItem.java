package placement_assistant;

import java.math.BigDecimal;
import java.util.List;

public record JobRecommendationItem(
        Integer jobId,
        String companyName,
        String jobRole,
        String jobType,
        List<String> matchingSkills,
        List<String> missingSkills,
        BigDecimal matchPercentage,
        BigDecimal minimumCgpa,
        String eligibilityExplanation,
        String recommendationExplanation) {

    public static JobRecommendationItem from(
            JobSkillMatchResponse match, String jobType, BigDecimal minimumCgpa, BigDecimal studentCgpa) {
        String eligibility = minimumCgpa == null
                ? "No minimum CGPA is set for this job."
                : "Your CGPA of " + display(studentCgpa) + " meets the minimum of " + display(minimumCgpa) + ".";
        String matched = match.matchingSkills().isEmpty()
                ? "No required skills matched."
                : "Matched skills: " + String.join(", ", match.matchingSkills()) + ".";
        String missing = match.missingSkills().isEmpty()
                ? "No required skills are missing."
                : "Skills to build: " + String.join(", ", match.missingSkills()) + ".";
        String reason = "Matches " + match.matchingSkills().size() + " of " + match.totalRequiredSkills()
                + " required skills (" + match.matchPercentage().stripTrailingZeros().toPlainString()
                + "%). " + matched + " " + missing;
        return new JobRecommendationItem(
                match.jobId(),
                match.companyName(),
                match.jobRole(),
                jobType,
                match.matchingSkills(),
                match.missingSkills(),
                match.matchPercentage(),
                minimumCgpa,
                eligibility,
                reason);
    }

    private static String display(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
