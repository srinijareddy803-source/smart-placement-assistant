package placement_assistant;

import java.util.List;
import java.util.Locale;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class StudentAuthenticationProvider {

    private final StudentRepository studentRepository;
    private final PasswordEncoder passwordEncoder;

    public StudentAuthenticationProvider(StudentRepository studentRepository, PasswordEncoder passwordEncoder) {
        this.studentRepository = studentRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public Authentication authenticate(String suppliedEmail, String password) {
        String email = suppliedEmail == null ? "" : suppliedEmail.trim().toLowerCase(Locale.ROOT);
        password = password == null ? "" : password;
        Student student = studentRepository.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(password, student.getPassword())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        StudentPrincipal principal = new StudentPrincipal(student.getStudentId(), student.getEmail());
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT")));
    }

}
