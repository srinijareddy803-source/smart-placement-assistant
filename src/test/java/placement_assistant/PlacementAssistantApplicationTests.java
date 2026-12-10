package placement_assistant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import java.util.Optional;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PlacementAssistantApplicationTests {

    private static final jakarta.validation.ValidatorFactory VALIDATOR_FACTORY =
            Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = VALIDATOR_FACTORY.getValidator();

    private StudentRepository studentRepository;
    private PasswordEncoder passwordEncoder;
    private StudentController controller;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        controller = new StudentController(
                studentRepository,
                passwordEncoder,
                new StudentAuthenticationProvider(studentRepository, passwordEncoder),
                new HttpSessionSecurityContextRepository(),
                CookieCsrfTokenRepository.withHttpOnlyFalse());
    }

    @AfterAll
    static void closeValidator() {
        VALIDATOR_FACTORY.close();
    }

    @Test
    void registrationHashesPasswordAndReturnsSafeStudentResponse() {
        RegisterStudentRequest request = registrationRequest();
        when(studentRepository.findByEmail("student@example.com")).thenReturn(Optional.empty());
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> {
            Student saved = invocation.getArgument(0);
            saved.setStudentId(42);
            return saved;
        });

        var response = controller.registerStudent(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("student@example.com", response.getBody().email());
        assertEquals(42, response.getBody().studentId());
        assertFalse(response.getBody().toString().contains("password"));
        verify(studentRepository).save(argThat(student ->
                !"StrongPass123".equals(student.getPassword())
                        && passwordEncoder.matches("StrongPass123", student.getPassword())
                        && "student@example.com".equals(student.getEmail())));
    }

    @Test
    void duplicateEmailReturnsConflict() {
        when(studentRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(existingStudent()));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.registerStudent(registrationRequest()));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(studentRepository, never()).save(any(Student.class));
    }

    @Test
    void concurrentDuplicateEmailReturnsConflict() {
        when(studentRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.empty(), Optional.of(existingStudent()));
        when(studentRepository.save(any(Student.class)))
                .thenThrow(new DataIntegrityViolationException("unique email constraint"));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.registerStudent(registrationRequest()));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    @Test
    void validLoginChecksBcryptHashAndReturnsSafeStudentResponse() {
        Student student = existingStudent();
        student.setPassword(passwordEncoder.encode("StrongPass123"));
        when(studentRepository.findByEmail("student@example.com")).thenReturn(Optional.of(student));
        LoginRequest request = new LoginRequest();
        request.setEmail("student@example.com");
        request.setPassword("StrongPass123");

        var response = controller.loginStudent(request, new MockHttpServletRequest(), new MockHttpServletResponse());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(student.getStudentId(), response.getBody().studentId());
        assertFalse(response.getBody().toString().contains("password"));
    }

    @Test
    void invalidLoginReturnsUnauthorized() {
        Student student = existingStudent();
        student.setPassword(passwordEncoder.encode("DifferentPass123"));
        when(studentRepository.findByEmail("student@example.com")).thenReturn(Optional.of(student));
        LoginRequest request = new LoginRequest();
        request.setEmail("student@example.com");
        request.setPassword("WrongPass123");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.loginStudent(request, new MockHttpServletRequest(), new MockHttpServletResponse()));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        assertEquals("Invalid email or password", exception.getReason());
    }

    @Test
    void registrationRequestRejectsInvalidFields() {
        RegisterStudentRequest request = new RegisterStudentRequest();
        request.setFullName(" ");
        request.setEmail("not-an-email");
        request.setPassword("short");
        assertFalse(VALIDATOR.validate(request).isEmpty());
    }

    private RegisterStudentRequest registrationRequest() {
        RegisterStudentRequest request = new RegisterStudentRequest();
        request.setFullName("Student Example");
        request.setEmail("student@example.com");
        request.setPassword("StrongPass123");
        request.setDegree("Computer Science");
        request.setGraduationYear(2027);
        return request;
    }

    private Student existingStudent() {
        Student student = new Student();
        student.setStudentId(7);
        student.setFullName("Student Example");
        student.setEmail("student@example.com");
        student.setDegree("Computer Science");
        student.setGraduationYear(2027);
        return student;
    }
}
