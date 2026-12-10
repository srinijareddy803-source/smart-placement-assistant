package placement_assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;

class DeploymentConfigurationTests {

    @Test
    void serverPortUsesRailwayPortThenLocalServerPortThenDefault() throws IOException {
        Properties properties = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("application.properties"));
        String portExpression = properties.getProperty("server.port");
        assertEquals("${PORT:${SERVER_PORT:8080}}", portExpression);

        assertEquals("4567", resolvePort(portExpression, Map.of("PORT", "4567", "SERVER_PORT", "8081")));
        assertEquals("8081", resolvePort(portExpression, Map.of("SERVER_PORT", "8081")));
        assertEquals("8080", resolvePort(portExpression, Map.of()));
        assertEquals("0.0.0.0", properties.getProperty("server.address"));
    }

    private String resolvePort(String expression, Map<String, String> variables) {
        MockEnvironment environment = new MockEnvironment();
        variables.forEach(environment::setProperty);
        return environment.resolveRequiredPlaceholders(expression);
    }
}
