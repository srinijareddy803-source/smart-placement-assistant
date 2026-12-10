package placement_assistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(PythonNlpProperties.class)
public class PlacementAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(PlacementAssistantApplication.class, args);
    }
}
