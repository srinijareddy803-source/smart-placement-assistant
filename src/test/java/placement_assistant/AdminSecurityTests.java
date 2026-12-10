package placement_assistant;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = {AdminDashboardController.class, AdminLoginController.class, JobController.class, StudentController.class, ResumeController.class})
@ImportAutoConfiguration({SecurityFilterAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class})
@Import({AdminSecurityConfiguration.class, PasswordConfig.class, StudentAuthenticationProvider.class})
class AdminSecurityTests {

    private static final String ADMIN_USERNAME = "admin-" + UUID.randomUUID();
    private static final String ADMIN_PASSWORD = UUID.randomUUID().toString();
    private static final String ADMIN_PASSWORD_HASH = new BCryptPasswordEncoder().encode(ADMIN_PASSWORD);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminDashboardService dashboardService;

    @MockitoBean
    private JobRepository jobRepository;

    @MockitoBean
    private JobApplicationRepository applicationRepository;

    @MockitoBean
    private StudentRepository studentRepository;

    @MockitoBean
    private ResumeService resumeService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @DynamicPropertySource
    static void adminConfiguration(DynamicPropertyRegistry registry) {
        registry.add("app.admin.username", () -> ADMIN_USERNAME);
        registry.add("app.admin.password-hash", () -> ADMIN_PASSWORD_HASH);
        registry.add("server.servlet.session.cookie.secure", () -> "false");
    }

    @Test
    void anonymousUsersCannotAccessAdminHtmlCssJavascriptOrApi() throws Exception {
        mockMvc.perform(get("/admin/index.html")).andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/login"));
        mockMvc.perform(get("/admin/admin.css")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/admin/admin.js")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/api/admin/dashboard/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/jobs")).andExpect(status().isOk());
        mockMvc.perform(post("/api/jobs").contentType(MediaType.APPLICATION_JSON).content(validJobJson()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/jobs/12").contentType(MediaType.APPLICATION_JSON).content(validJobJson()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/jobs/12")).andExpect(status().isForbidden());
        when(studentRepository.findByEmail("new@example.com")).thenReturn(java.util.Optional.empty());
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> {
            Student student = invocation.getArgument(0); student.setStudentId(81); return student;
        });
        var registrationCsrf = mockMvc.perform(get("/")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(registrationCsrf);
        mockMvc.perform(post("/api/students/register")
                        .cookie(registrationCsrf)
                        .header("X-XSRF-TOKEN", registrationCsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Student\",\"email\":\"new@example.com\",\"password\":\"StrongPass321\",\"degree\":\"CS\",\"graduationYear\":2027}"))
                .andExpect(status().isCreated());
        Student student = new Student(); student.setStudentId(82); student.setFullName("Student");
        student.setEmail("student@example.com"); student.setPassword(passwordEncoder.encode("StudentPass321"));
        when(studentRepository.findByEmail("student@example.com")).thenReturn(java.util.Optional.of(student));
        MvcResult csrfPage = mockMvc.perform(get("/")).andReturn();
        var studentCsrfCookie = csrfPage.getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(studentCsrfCookie);
        mockMvc.perform(post("/api/students/login").cookie(studentCsrfCookie)
                        .param("_csrf", studentCsrfCookie.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"password\":\"StudentPass321\"}"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.password").doesNotExist());
    }

    @Test
    void studentRegistrationRejectsRequestsWithoutCsrfToken() throws Exception {
        mockMvc.perform(post("/api/students/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Student\",\"email\":\"new@example.com\",\"password\":\"StrongPass321\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentFrontendAndPublicJobReadRoutesRemainAccessible() throws Exception {
        when(jobRepository.findAll()).thenReturn(java.util.List.of());
        when(jobRepository.findByJobTypeIgnoreCase("IT")).thenReturn(java.util.List.of());
        when(jobRepository.findByCompanyNameContainingIgnoreCaseOrJobRoleContainingIgnoreCase("engineer", "engineer"))
                .thenReturn(java.util.List.of());

        mockMvc.perform(get("/student/index.html")).andExpect(status().isOk());
        mockMvc.perform(get("/api/jobs")).andExpect(status().isOk());
        mockMvc.perform(get("/api/jobs/12")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/jobs/type/IT")).andExpect(status().isOk());
        mockMvc.perform(get("/api/jobs/search").param("keyword", "engineer")).andExpect(status().isOk());
    }

    @Test
    void unmatchedRoutesAreDeniedByDefault() throws Exception {
        mockMvc.perform(get("/api/unmatched-route")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/unmatched-route")).andExpect(status().is3xxRedirection());
    }

    @Test
    void studentLoginCreatesSessionAndRestrictsStudentDataToItsOwner() throws Exception {
        Student student = new Student();
        student.setStudentId(82);
        student.setFullName("Student");
        student.setEmail("student@example.com");
        student.setPassword(passwordEncoder.encode("StudentPass321"));
        when(studentRepository.findByEmail("student@example.com")).thenReturn(java.util.Optional.of(student));
        when(resumeService.getStudentResumes(82)).thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/students/82/resumes"))
                .andExpect(status().isUnauthorized());

        var csrfPage = mockMvc.perform(get("/")).andReturn();
        var csrf = csrfPage.getResponse().getCookie("XSRF-TOKEN");
        MvcResult login = mockMvc.perform(post("/api/students/login").cookie(csrf)
                        .param("_csrf", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"password\":\"StudentPass321\"}"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.studentId").value(82))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.password").doesNotExist())
                .andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(session, "Successful student login must create a session");

        mockMvc.perform(get("/api/students/82/resumes").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/students/83/resumes").session(session))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verify(resumeService).getStudentResumes(82);
        org.mockito.Mockito.verifyNoMoreInteractions(resumeService);

        var freshCsrfPage = mockMvc.perform(get("/").session(session)).andReturn();
        var logoutCsrf = freshCsrfPage.getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(post("/logout").session(session).cookie(logoutCsrf)
                        .param("_csrf", logoutCsrf.getValue()))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/api/students/82/resumes").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentResumeUploadRequiresFreshCsrfHeaderAndPreservesOwnership() throws Exception {
        Student student = new Student();
        student.setStudentId(82);
        student.setFullName("Student");
        student.setEmail("student@example.com");
        student.setPassword(passwordEncoder.encode("StudentPass321"));
        when(studentRepository.findByEmail("student@example.com")).thenReturn(java.util.Optional.of(student));

        var csrfPage = mockMvc.perform(get("/")).andReturn();
        var preLoginCsrf = csrfPage.getResponse().getCookie("XSRF-TOKEN");
        MvcResult login = mockMvc.perform(post("/api/students/login").cookie(preLoginCsrf)
                        .param("_csrf", preLoginCsrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"password\":\"StudentPass321\"}"))
                .andExpect(status().isOk()).andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);

        var refreshed = mockMvc.perform(get("/").session(session)).andReturn();
        var csrf = refreshed.getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(csrf);

        MockMultipartFile file = new MockMultipartFile("file", "resume.pdf", "application/pdf", new byte[]{1});
        mockMvc.perform(multipart("/api/students/82/resume").file(file).session(session).cookie(csrf))
                .andExpect(status().isForbidden());

        when(resumeService.upload(org.mockito.ArgumentMatchers.eq(82), any()))
                .thenReturn(new ResumeResponse(9, 82, "resume.pdf", null, null));
        mockMvc.perform(multipart("/api/students/82/resume").file(file).session(session).cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.studentId").value(82));

        mockMvc.perform(multipart("/api/students/83/resume").file(file).session(session).cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidStudentLoginDoesNotCreateAuthenticatedSession() throws Exception {
        Student student = new Student();
        student.setStudentId(82);
        student.setEmail("student@example.com");
        student.setPassword(passwordEncoder.encode("StudentPass321"));
        when(studentRepository.findByEmail("student@example.com")).thenReturn(java.util.Optional.of(student));
        var csrfPage = mockMvc.perform(get("/")).andReturn();
        var csrf = csrfPage.getResponse().getCookie("XSRF-TOKEN");

        mockMvc.perform(post("/api/students/login").cookie(csrf).param("_csrf", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"password\":\"WrongPass321\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.password").doesNotExist());
        mockMvc.perform(get("/api/students/82/resumes"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void configuredAdminCanLoginAndUseDashboardAndJobMutationRoutesWithCsrf() throws Exception {
        var loginPage = mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("name=\"username\"")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("name=\"password\"")))
                .andReturn();
        var csrfCookie = loginPage.getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(csrfCookie, "Login page must set the CSRF cookie");
        MvcResult login = mockMvc.perform(post("/login").param("username", ADMIN_USERNAME).param("password", ADMIN_PASSWORD)
                        .cookie(csrfCookie).param("_csrf", csrfCookie.getValue()))
                .andExpect(authenticated().withRoles("ADMIN"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/admin/index.html"))
                .andReturn();

        var session = login.getRequest().getSession(false);
        when(dashboardService.statistics()).thenReturn(
                new AdminDashboardStatsResponse(3, 8, 5, 3, 4,
                        java.util.Map.of("Applied", 2L, "Shortlisted", 1L, "Interview", 1L,
                                "Selected", 0L, "Rejected", 0L)));
        mockMvc.perform(get("/admin/index.html").session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/admin.css").session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/admin.js").session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard/stats")
                        .session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.totalStudents").value(3));
        when(jobRepository.save(any(Job.class))).thenAnswer(invocation -> {
            Job job = invocation.getArgument(0); job.setJobId(12); return job;
        });
        mockMvc.perform(post("/api/jobs").session((org.springframework.mock.web.MockHttpSession) session)
                        .cookie(csrfCookie).param("_csrf", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(validJobJson()))
                .andExpect(status().isCreated());
        when(jobRepository.findById(12)).thenReturn(java.util.Optional.of(testJob()));
        mockMvc.perform(put("/api/jobs/12").session((org.springframework.mock.web.MockHttpSession) session)
                        .cookie(csrfCookie).param("_csrf", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(validJobJson()))
                .andExpect(status().isOk());
        when(applicationRepository.existsByJobId(12)).thenReturn(false);
        mockMvc.perform(delete("/api/jobs/12").session((org.springframework.mock.web.MockHttpSession) session)
                        .cookie(csrfCookie).param("_csrf", csrfCookie.getValue()))
                .andExpect(status().isNoContent());
    }

    @Test
    void studentRoleCannotUseAdminOrJobMutationRoutesAndUnsafeRequestsRequireCsrf() throws Exception {
        var csrf = mockMvc.perform(get("/")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(csrf);
        mockMvc.perform(get("/api/admin/dashboard/stats").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("student").roles("STUDENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/jobs")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("student").roles("STUDENT"))
                        .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(validJobJson()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/jobs/12")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("student").roles("STUDENT"))
                        .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(validJobJson()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/jobs/12")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("student").roles("STUDENT"))
                        .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/jobs")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(ADMIN_USERNAME).roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/index.html").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("student").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongAdminPasswordDoesNotAuthenticate() throws Exception {
        var loginPage = mockMvc.perform(get("/login")).andReturn();
        var csrfCookie = loginPage.getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(post("/login").param("username", ADMIN_USERNAME).param("password", "invalid-" + UUID.randomUUID())
                        .cookie(csrfCookie).param("_csrf", csrfCookie.getValue()))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/login?error"));
        mockMvc.perform(get("/login").param("error", ""))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("username or password is incorrect")));
    }

    @Test
    void logoutInvalidatesSessionAndShowsSuccessMessage() throws Exception {
        var loginPage = mockMvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
        var csrfCookie = loginPage.getResponse().getCookie("XSRF-TOKEN");
        MvcResult login = mockMvc.perform(post("/login").param("username", ADMIN_USERNAME).param("password", ADMIN_PASSWORD)
                        .cookie(csrfCookie).param("_csrf", csrfCookie.getValue()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(post("/logout").session(session).cookie(csrfCookie).param("_csrf", csrfCookie.getValue()))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/login?logout"));
        mockMvc.perform(get("/login").param("logout", ""))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("signed out successfully")));
        mockMvc.perform(get("/admin/index.html")).andExpect(status().is3xxRedirection());
    }

    @Test
    void missingOrMalformedAdminCredentialsFailConfigurationSafely() {
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        AdminSecurityConfiguration configuration = new AdminSecurityConfiguration();
        assertThrows(IllegalStateException.class,
                () -> configuration.adminUserDetailsService(encoder, "", ""));
        assertThrows(IllegalStateException.class,
                () -> configuration.adminUserDetailsService(encoder, "admin", "not-a-bcrypt-hash"));
    }

    private String validJobJson() {
        return "{\"companyName\":\"Example Systems\",\"jobRole\":\"Developer\",\"jobType\":\"IT\"}";
    }

    private Job testJob() {
        Job job = new Job(); job.setJobId(12); job.setCompanyName("Example Systems");
        job.setJobRole("Developer"); job.setJobType("IT"); return job;
    }
}

