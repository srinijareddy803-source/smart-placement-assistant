package placement_assistant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class AdminLoginController {

    @GetMapping("/login")
    @ResponseBody
    public ResponseEntity<String> loginPage() throws IOException {
        ClassPathResource page = new ClassPathResource("static/login.html");
        try (var input = page.getInputStream()) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }
}
