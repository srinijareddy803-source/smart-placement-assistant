package placement_assistant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class PythonNlpIntegrationTests {

    @Test
    void postsResumeTextAndMapsAllSkillsAndSectionFlags() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://127.0.0.1:8001");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PythonNlpClient client = new PythonNlpClient(builder.build());
        String resumeText = "Fictional resume text: Java and VHDL";
        server.expect(requestTo("http://127.0.0.1:8001/v1/resume/analyze"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"resume_text\":\"" + resumeText + "\"}"))
                .andRespond(withSuccess("""
                        {
                          "schema_version":"1.0", "status":"ok",
                          "analysis_method":"spaCy PhraseMatcher skill lexicon + normalized section-heading rules",
                          "spacy_model":"blank_en",
                          "identified_skills":[
                            {"name":"Java","category":"technical","occurrence_count":2,"match_method":"spacy_phrase_matcher"},
                            {"name":"VHDL","category":"technical","occurrence_count":1,"match_method":"spacy_phrase_matcher"}
                          ],
                          "sections":{"education":true,"experience":true,"projects":true,
                            "technical_skills":true,"certifications":false}
                        }
                        """, MediaType.APPLICATION_JSON));

        PythonNlpResponse response = client.analyze(resumeText).orElseThrow();
        assertEquals(List.of("Java", "VHDL"), response.identified_skills().stream()
                .map(PythonNlpResponse.SkillMention::name).toList());
        assertTrue(response.sections().education());
        assertTrue(response.sections().experience());
        assertTrue(response.sections().projects());
        assertTrue(response.sections().technical_skills());
        assertFalse(response.sections().certifications());
        server.verify();
    }

    @Test
    void malformedResponseAndTimeoutAreReturnedAsUnavailable() {
        RestClient.Builder malformedBuilder = RestClient.builder().baseUrl("http://127.0.0.1:8001");
        MockRestServiceServer malformedServer = MockRestServiceServer.bindTo(malformedBuilder).build();
        malformedServer.expect(requestTo("http://127.0.0.1:8001/v1/resume/analyze"))
                .andRespond(withSuccess("{not-json", MediaType.APPLICATION_JSON));
        assertTrue(new PythonNlpClient(malformedBuilder.build()).analyze("fictional text").isEmpty());
        malformedServer.verify();

        RestClient.Builder timeoutBuilder = RestClient.builder().baseUrl("http://127.0.0.1:8001");
        MockRestServiceServer timeoutServer = MockRestServiceServer.bindTo(timeoutBuilder).build();
        timeoutServer.expect(requestTo("http://127.0.0.1:8001/v1/resume/analyze"))
                .andRespond(request -> { throw new ResourceAccessException("simulated timeout"); });
        assertTrue(new PythonNlpClient(timeoutBuilder.build()).analyze("fictional text").isEmpty());
        timeoutServer.verify();
    }

    @Test
    void serviceUsesPythonSkillsAndFallsBackToJavaWhenUnavailable() {
        PythonNlpClient client = mock(PythonNlpClient.class);
        ResumeSkillAnalysisService service = new ResumeSkillAnalysisService(
                client, new ResumeSkillExtractor(), new ResumeScoreCalculator());
        PythonNlpResponse.ResumeSections sections = new PythonNlpResponse.ResumeSections(true, false, true, true, false);
        PythonNlpResponse response = new PythonNlpResponse("1.0", "ok", "lexicon", "blank_en", List.of(
                new PythonNlpResponse.SkillMention("Node.js", "technical", 2, "spacy_phrase_matcher")), sections);

        when(client.analyze("Skills\nNodeJS and Java")).thenReturn(Optional.of(response));
        ResumeSkillAnalysis pythonAnalysis = service.analyze("Skills\nNodeJS and Java");
        assertEquals(List.of("Node.js"), pythonAnalysis.skills());
        assertEquals(sections, pythonAnalysis.sections());
        assertEquals(ResumeSkillAnalysis.Source.PYTHON, pythonAnalysis.source());

        when(client.analyze("Skills\nJava and SQL")).thenReturn(Optional.empty());
        ResumeSkillAnalysis fallbackAnalysis = service.analyze("Skills\nJava and SQL");
        assertEquals(List.of("Java", "SQL"), fallbackAnalysis.skills());
        assertTrue(fallbackAnalysis.sections().technical_skills());
        assertEquals(ResumeSkillAnalysis.Source.JAVA_FALLBACK, fallbackAnalysis.source());
    }

    @Test
    void pythonSkillsAndSectionsUseTheExistingJavaScoreFormula() {
        ResumeScoreCalculator calculator = new ResumeScoreCalculator();
        PythonNlpResponse.ResumeSections sections = new PythonNlpResponse.ResumeSections(
                false, false, false, true, false);
        var score = calculator.calculate("No recognizable Java heading", 3, sections);

        assertEquals("10.00", score.sectionScore().toPlainString());
        assertEquals("9.38", score.skillScore().toPlainString());
        assertEquals("19.38", score.totalScore().toPlainString());
        assertEquals(10, score.sectionPoints().get("Skills"));
        assertEquals(0, score.sectionPoints().get("Education"));
    }

    @Test
    void configuredDefaultsUseLoopbackAndShortTimeouts() {
        PythonNlpProperties properties = new PythonNlpProperties(null, null, null);
        assertEquals("http://127.0.0.1:8001", properties.baseUrl());
        assertEquals(Duration.ofSeconds(1), properties.connectTimeout());
        assertEquals(Duration.ofSeconds(3), properties.readTimeout());
        assertThrows(IllegalArgumentException.class, () -> new PythonNlpProperties(
                "https://external.example", Duration.ofSeconds(1), Duration.ofSeconds(3)));
    }

    @Test
    void acceptsRailwayPrivateNlpHostsAndRejectsExternalOrMalformedHosts() {
        PythonNlpProperties properties = new PythonNlpProperties(
                "http://nlp-service.railway.internal:8000", Duration.ofSeconds(1), Duration.ofSeconds(3));
        assertEquals("http://nlp-service.railway.internal:8000", properties.baseUrl());

        assertThrows(IllegalArgumentException.class, () -> new PythonNlpProperties(
                "http://nlp-service.example.com:8000", Duration.ofSeconds(1), Duration.ofSeconds(3)));
        assertThrows(IllegalArgumentException.class, () -> new PythonNlpProperties(
                "http://railway.internal:8000", Duration.ofSeconds(1), Duration.ofSeconds(3)));
        assertThrows(IllegalArgumentException.class, () -> new PythonNlpProperties(
                "http://user@nlp-service.railway.internal:8000", Duration.ofSeconds(1), Duration.ofSeconds(3)));
        assertThrows(IllegalArgumentException.class, () -> new PythonNlpProperties(
                "http://nlp-service.railway.internal", Duration.ofSeconds(1), Duration.ofSeconds(3)));
    }
}
