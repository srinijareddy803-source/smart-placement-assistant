package placement_assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class SkillNameNormalizerTests {
    @Test
    void mapsCommonAliasesAndAbbreviationsToCanonicalNames() {
        SkillNameNormalizer normalizer = new SkillNameNormalizer();

        assertEquals("Node.js", normalizer.normalize("NodeJS"));
        assertEquals("JavaScript", normalizer.normalize("JS"));
        assertEquals("Google Cloud Platform", normalizer.normalize("GCP"));
        assertEquals("C++", normalizer.normalize("C plus plus"));
        assertEquals("Digital Signal Processing", normalizer.normalize("DSP"));
        assertEquals("FreeRTOS", normalizer.normalize("Free RTOS"));
        assertEquals("Machine Learning", normalizer.normalize("ML"));
        assertEquals("Data Structures and Algorithms", normalizer.normalize("DSA"));
        assertEquals("CI/CD", normalizer.normalize("CI/CD"));
    }

    @Test
    void parserDeduplicatesAliasesAndPreservesUnsupportedRequirementText() {
        SkillNameNormalizer normalizer = new SkillNameNormalizer();
        JobRequiredSkillParser parser = new JobRequiredSkillParser(new ResumeSkillExtractor(), normalizer);

        assertEquals(List.of("Node.js", "Google Cloud Platform", "Data Structures and Algorithms",
                        "CI/CD", "Unlisted Research Tool"),
                parser.parse("NodeJS, Node.js, GCP, Google Cloud Platform, DSA, "
                        + "Data Structures and Algorithms, CI/CD, Unlisted Research Tool"));
    }
}
