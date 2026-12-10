package placement_assistant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/students")
@Validated
public class StudentController {

    private final StudentRepository studentRepository;
    private final PasswordEncoder passwordEncoder;
    private final StudentAuthenticationProvider studentAuthenticationProvider;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;

    public StudentController(
            StudentRepository studentRepository,
            PasswordEncoder passwordEncoder,
            StudentAuthenticationProvider studentAuthenticationProvider,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository) {

        this.studentRepository = studentRepository;
        this.passwordEncoder = passwordEncoder;
        this.studentAuthenticationProvider = studentAuthenticationProvider;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    @PostMapping("/register")
    public ResponseEntity<StudentResponse> registerStudent(
            @Valid @RequestBody RegisterStudentRequest request) {

        String email = request.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        if (studentRepository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }

        Student student = new Student();
        student.setFullName(request.getFullName().trim());
        student.setEmail(email);
        student.setPassword(passwordEncoder.encode(request.getPassword()));
        student.setDegree(request.getDegree() == null ? null : request.getDegree().trim());
        if (request.getGraduationYear() != null) {
            student.setGraduationYear(request.getGraduationYear());
        }

        Student savedStudent;
        try {
            savedStudent = studentRepository.save(student);
        } catch (DataIntegrityViolationException exception) {
            // The unique database constraint also protects against two requests racing.
            if (studentRepository.findByEmail(email).isPresent()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
            }
            throw exception;
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(StudentResponse.from(savedStudent));
    }

    @PostMapping("/login")
    public ResponseEntity<StudentResponse> loginStudent(
            @Valid @RequestBody LoginRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response) {

        String email = loginRequest.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        Authentication authentication;
        try {
            authentication = studentAuthenticationProvider.authenticate(
                    email, loginRequest.getPassword());
        } catch (BadCredentialsException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        // Rotate any pre-authentication session before storing the authenticated context.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        // A pre-login CSRF token must not survive the change in authentication state.
        csrfTokenRepository.saveToken(null, request, response);

        Student student = studentRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return ResponseEntity.ok(StudentResponse.from(student));
    }
}
