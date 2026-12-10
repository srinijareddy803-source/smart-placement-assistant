package placement_assistant;

import java.util.List;

public record PythonNlpResponse(
        String schema_version,
        String status,
        String analysis_method,
        String spacy_model,
        List<SkillMention> identified_skills,
        ResumeSections sections) {

    public record SkillMention(String name, String category, int occurrence_count, String match_method) { }

    public record ResumeSections(
            boolean education,
            boolean experience,
            boolean projects,
            boolean technical_skills,
            boolean certifications) { }
}
