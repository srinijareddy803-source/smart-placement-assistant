package placement_assistant;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class JobRequiredSkillParser {

    private static final Pattern SKILL_SEPARATOR = Pattern.compile(
            "[,;\\n\\r|\\x{2022}]+|\\band\\b|(?<!CI)/(?!CD)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EDGE_PUNCTUATION = Pattern.compile("^[\\s\\\"'`\\[\\](){}:]+|[\\s\\\"'`\\[\\](){}.,:]+$");
    private static final Pattern REQUIRED_PREFIX = Pattern.compile("(?i)^required\\s+skills?\\s*:\\s*");

    private final ResumeSkillExtractor skillExtractor;
    private final SkillNameNormalizer skillNameNormalizer;

    public JobRequiredSkillParser(ResumeSkillExtractor skillExtractor, SkillNameNormalizer skillNameNormalizer) {
        this.skillExtractor = skillExtractor;
        this.skillNameNormalizer = skillNameNormalizer;
    }

    public List<String> parse(String requiredSkillsText) {
        if (requiredSkillsText == null || requiredSkillsText.isBlank()) {
            return List.of();
        }

        LinkedHashMap<String, String> uniqueSkills = new LinkedHashMap<>();
        String splitSafeText = requiredSkillsText
                .replaceAll("(?i)data structures\\s+and\\s+algorithms", "Data Structures & Algorithms")
                .replaceAll("(?i)continuous integration\\s+and\\s+delivery", "continuous integration + delivery");
        for (String part : SKILL_SEPARATOR.split(splitSafeText)) {
            String cleanedPart = cleanPart(part);
            if (cleanedPart.isBlank()) {
                continue;
            }

            List<String> recognizedSkills = skillExtractor.extractSkills(cleanedPart);
            if (recognizedSkills.isEmpty()) {
                String normalized = skillNameNormalizer.normalize(cleanedPart);
                uniqueSkills.putIfAbsent(skillNameNormalizer.comparisonKey(normalized), normalized);
            } else {
                for (String skill : recognizedSkills) {
                    String normalized = skillNameNormalizer.normalize(skill);
                    uniqueSkills.putIfAbsent(skillNameNormalizer.comparisonKey(normalized), normalized);
                }
            }
        }
        return new ArrayList<>(uniqueSkills.values());
    }

    private String cleanPart(String part) {
        String withoutPrefix = REQUIRED_PREFIX.matcher(part.trim()).replaceFirst("");
        return EDGE_PUNCTUATION.matcher(withoutPrefix).replaceAll("").trim();
    }
}
