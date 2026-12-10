package placement_assistant;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class ResumeSkillExtractor {

    private static final List<SkillRule> SKILL_RULES = List.of(
            rule("Java", "Java"),
            rule("Python", "Python"),
            rule("C++", "C\\+\\+"),
            rule("C", "C(?![\\p{L}\\p{N}_+#])"),
            rule("SQL", "SQL"),
            rule("HTML", "HTML"),
            rule("CSS", "CSS"),
            rule("JavaScript", "JavaScript"),
            rule("OOP", "OOP"),
            rule("DSA", "DSA"),
            rule("Embedded C", "Embedded[\\s-]+C"),
            rule("Microcontrollers", "Microcontrollers?"),
            rule("RTOS", "RTOS"),
            rule("MATLAB", "MATLAB"),
            rule("Communication Skills", "Communication[\\s-]+Skills"),
            rule("Problem Solving", "Problem[\\s-]+Solving")
    );

    public List<String> extractSkills(String resumeText) {
        if (resumeText == null || resumeText.isBlank()) {
            return List.of();
        }
        return SKILL_RULES.stream()
                .filter(rule -> rule.pattern().matcher(resumeText).find())
                .map(SkillRule::displayName)
                .toList();
    }

    public static int supportedSkillCount() {
        return SKILL_RULES.size();
    }

    private static SkillRule rule(String displayName, String term) {
        String expression = "(?<![\\p{L}\\p{N}_])" + term + "(?![\\p{L}\\p{N}_])";
        return new SkillRule(displayName, Pattern.compile(expression, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
    }

    private record SkillRule(String displayName, Pattern pattern) { }
}
