package placement_assistant;

import java.util.List;

public record ResumeSkillAnalysis(List<String> skills, PythonNlpResponse.ResumeSections sections, Source source) {
    public enum Source { PYTHON, JAVA_FALLBACK }
}
