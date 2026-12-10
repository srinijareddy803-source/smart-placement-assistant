# Smart Placement Assistant

A student placement support application that combines resume analysis with job matching, recommendations, skill-gap insights, and application tracking. The project uses a Spring Boot backend, a separate Python NLP service, a MySQL database, and static HTML/CSS/JavaScript student and admin interfaces.

## Objectives

- Help students understand how their resumes align with IT and Core/ECE opportunities.
- Present job recommendations with matched and missing skills and optional CGPA eligibility information.
- Turn identified skill gaps into a learning roadmap.
- Give administrators tools to manage job listings and review placement activity.

## Features

### Student

- Register and sign in using session-based authentication.
- Upload PDF resumes; extract resume text and calculate a Java-side resume score.
- Analyze resume skills and sections with the local Python NLP service, with a Java extractor fallback.
- Browse and search jobs, view skill matches, and receive separate IT and Core recommendation groups.
- Review skill gaps and a rule-based learning roadmap.
- Apply to jobs and track application statuses.

### Administrator

- Sign in through the admin login page.
- Create, update, list, and delete jobs (deletion is prevented when a job has applications).
- View student and application information and dashboard statistics.

## Technology stack

| Area | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.0, Spring MVC, Spring Security, Spring Data JPA, Bean Validation |
| Resume processing | Apache PDFBox, Java scoring and fallback skill extraction |
| NLP service | Python 3.11–3.13, FastAPI, Uvicorn, Pydantic 2, spaCy |
| Database | MySQL, MySQL Connector/J |
| Frontend | Static HTML, CSS, and JavaScript served by Spring Boot |
| Tests | Maven/JUnit/Spring test dependencies; pytest |

The Python analyzer uses a spaCy PhraseMatcher and explicit skill aliases plus rule-based section headings. It is lightweight rule-based NLP, not a trained machine-learning model.

## Architecture

```text
Browser
  └── Spring Boot static student/admin pages
        └── Spring Boot REST APIs and session/CSRF security
              ├── MySQL via Spring Data JPA
              └── Python FastAPI NLP service (private local HTTP)
                    └── spaCy-based phrase and section analysis
```

Spring Boot owns authentication, authorization, persistence, PDF text extraction, scoring, job matching, and recommendations. It sends extracted resume text to the Python service for skill and section analysis. The Python service does not connect to MySQL. If Python is unavailable or its response cannot be used, Java uses its existing skill extractor fallback.

## Project structure

```text
.
├── nlp-service/
│   ├── app/
│   │   ├── main.py                 FastAPI health and resume-analysis endpoints
│   │   ├── schemas.py              Validated request and response models
│   │   └── nlp/analyzer.py         spaCy alias matching and section detection
│   ├── tests/                      API and extraction tests with fictional fixtures
│   ├── requirements.txt            Pinned Python dependencies
│   └── README.md                   NLP service-specific instructions
├── src/
│   ├── main/java/placement_assistant/  Spring Boot APIs, services, security, entities
│   ├── main/resources/
│   │   ├── application.properties     Application and service configuration
│   │   ├── application-local.properties  Local HTTP development cookie setting
│   │   └── static/
│   │       ├── student/               Student registration, login, and dashboard
│   │       ├── admin/                 Admin dashboard
│   │       └── login.html             Admin sign-in page
│   └── test/java/placement_assistant/ Java tests
├── database/
│   └── schema_fresh_install.sql       Proposed schema for a new, empty database only
├── .gitignore                         Generated files, IDE state, and local secrets
├── .mvn/wrapper/                     Maven wrapper configuration
├── mvnw, mvnw.cmd                    Maven wrapper scripts
├── pom.xml                           Maven project definition
└── README.md                         Project and setup documentation
```

## Prerequisites

- Java 21.
- MySQL with a database whose existing schema matches the JPA entities.
- Python 3.11–3.13 and pip.
- PowerShell on Windows, or a shell that can run the Maven wrapper and Python virtual environment commands.

Spring Boot does not provision database tables. A proposed schema for a **new, empty MySQL database only** is provided at [`database/schema_fresh_install.sql`](database/schema_fresh_install.sql); it has not been compared with or applied to any existing database. Hibernate uses `ddl-auto=validate`, so configure a compatible schema before starting Spring Boot. See the fresh-install instructions below.

## MySQL and environment configuration

Spring Boot reads its database settings from environment variables. **For this project run, set `DB_URL` explicitly to `smart_placement_test` before every startup.** The source fallback names `smart_placement_assistant`; do not rely on that fallback for testing. Hibernate is configured with `ddl-auto=validate`.

| Variable | Purpose | Default / requirement |
| --- | --- | --- |
| `DB_URL` | JDBC URL for the selected MySQL database | Source fallback: `jdbc:mysql://localhost:3306/smart_placement_assistant`; override to `smart_placement_test` for this run |
| `DB_USERNAME` | MySQL account | `root` |
| `DB_PASSWORD` | MySQL password | Required; no default |
| `ADMIN_USERNAME` | Admin login username | Required |
| `ADMIN_PASSWORD_HASH` | BCrypt hash for the admin password | Required; valid BCrypt hash with work factor at least 10 |
| `ADMIN_SESSION_COOKIE_SECURE` | Mark session and CSRF cookies Secure | Defaults to `true`; use HTTPS in deployed environments |
| `NLP_SERVICE_URL` | Local Python service URL | `http://127.0.0.1:8001`; current Java configuration accepts loopback HTTP only |
| `NLP_CONNECT_TIMEOUT` | NLP connection timeout | `1s` |
| `NLP_READ_TIMEOUT` | NLP response timeout | `3s` |

Set secrets in your shell or a protected local environment file that is not committed. Do not put real passwords, password hashes, cookies, or tokens in this README or source control. For plain HTTP local development, set `ADMIN_SESSION_COOKIE_SECURE=false`; keep Secure cookies enabled behind HTTPS in deployment.

PowerShell example (replace placeholders locally; do not commit the values):

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/smart_placement_test"
$env:DB_USERNAME = "<your database username>"
$env:DB_PASSWORD = "<your database password>"
$env:ADMIN_USERNAME = "<your admin username>"
$env:ADMIN_PASSWORD_HASH = "<your BCrypt password hash>"
$env:ADMIN_SESSION_COOKIE_SECURE = "false"
```

The application fails startup if admin credentials are not configured or the supplied BCrypt hash is invalid or below the required work factor.

## Start the Python NLP service

From the repository root, in a dedicated terminal:

```powershell
cd nlp-service
py -3.13 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python -m uvicorn app.main:app --host 127.0.0.1 --port 8001
```

On macOS/Linux, activate with `source .venv/bin/activate`. The service listens on loopback port 8001 by default.

- Health: `GET http://127.0.0.1:8001/health`
- Analyze: `POST http://127.0.0.1:8001/v1/resume/analyze`

The analysis request is JSON with a `resume_text` field (1–100,000 characters). The service is intended for private calls from Spring Boot. Do not expose it publicly; it currently has no service authentication.

## Start Spring Boot

Configure the environment variables above and ensure the compatible MySQL database is running. From the repository root, in another terminal:

```powershell
.\mvnw.cmd spring-boot:run
```

On macOS/Linux:

```sh
./mvnw spring-boot:run
```

The application listens on port 8080 by default. For the disposable test database described above, set `$env:SERVER_PORT = "8081"` before startup; keep `DB_URL` explicitly pointed to that database. The local NLP URL defaults to port 8001. The student entry page is:

- `http://localhost:8081/student/index.html`

The student dashboard is served at `/student/dashboard.html` after sign-in. The admin sign-in page is `/login`, and the admin dashboard is at `/admin/index.html`. Use the same host and port selected above.
## Student and admin sign-in flows

### Student

1. Open `/student/index.html`.
2. Register with the form, or sign in with an existing account.
3. The page obtains the CSRF cookie and sends its value in the `X-XSRF-TOKEN` request header for protected POST requests.
4. Spring Boot stores the authenticated student in the server-side session and sets the `JSESSIONID` cookie. The frontend keeps only display/profile details in session storage, not credentials or session tokens.
5. The frontend refreshes the CSRF token after login because authentication changes invalidate the previous token.

Registration is available at `POST /api/students/register`; login is `POST /api/students/login`. Student data routes require the matching authenticated student session.

### Admin

1. Open `/login`.
2. Sign in using `ADMIN_USERNAME` and the password corresponding to the configured BCrypt hash.
3. Spring Security establishes a session and redirects the admin to `/admin/index.html`.
4. Admin requests use the session cookie and CSRF token. Logout is handled by Spring Security at `POST /logout`.

For browser access over HTTPS, cookies are configured HttpOnly/SameSite=Lax, with Secure enabled by default. CSRF tokens are intentionally available to same-origin JavaScript through the XSRF cookie.

## API overview

All routes are served by Spring Boot on the configured server port (8080 by default). Student routes require a signed-in session whose student ID matches the route parameter. All unsafe requests, including student registration and login, require a valid CSRF token.

| Route | Purpose | Access |
| --- | --- | --- |
| `POST /api/students/register` | Register student | Public; valid CSRF token required |
| `POST /api/students/login` | Student login | Public; valid CSRF token required; session login |
| `GET /api/jobs`, `GET /api/jobs/{id}` | List or get jobs | Public |
| `GET /api/jobs/search?keyword=...` | Search jobs | Public |
| `GET /api/jobs/type/{IT-or-Core}` | Filter by job type | Public |
| `POST /api/jobs`, `PUT /api/jobs/{id}`, `DELETE /api/jobs/{id}` | Manage job listings | Admin |
| `POST /api/students/{studentId}/resumes` | Upload PDF as multipart field `file` | Matching student session |
| `GET /api/students/{studentId}/resumes` | List resumes | Matching student session |
| `GET /api/students/{studentId}/resumes/{resumeId}` | Get resume | Matching student session |
| `POST /api/students/{studentId}/resumes/{resumeId}/analyze` | Analyze a resume | Matching student session |
| `GET /api/students/{studentId}/recommendations?cgpa=...` | Get recommendations | Matching student session |
| `GET /api/students/{studentId}/jobs/{jobId}/skill-match` | Match latest resume to job | Matching student session |
| `GET /api/students/{studentId}/resumes/{resumeId}/jobs/{jobId}/skill-gap` | Analyze skill gap | Matching student session |
| `GET /api/students/{studentId}/resumes/{resumeId}/jobs/{jobId}/learning-roadmap` | Get learning roadmap | Matching student session |
| `POST /api/students/{studentId}/applications` | Apply to a job | Matching student session |
| `GET /api/students/{studentId}/applications` | List applications; optional `status` filter | Matching student session |
| `PATCH /api/students/{studentId}/applications/{applicationId}/status` | Update application status | Matching student session |
| `GET /api/admin/students`, `GET /api/admin/students/{studentId}` | View students | Admin |
| `GET /api/admin/applications` | View/filter applications | Admin |
| `GET /api/admin/dashboard/stats` | Dashboard summary | Admin |

Resume upload also has a singular compatibility alias at `/api/students/{studentId}/resume`. The local Python service provides `GET /health` and `POST /v1/resume/analyze`; it is not a public student API.

## Tests

Run the complete Java test suite from the repository root:

```powershell
.\mvnw.cmd test
```

Run Python service tests:

```powershell
cd nlp-service
python -m pytest -q -s
```

The NLP fixtures are fictional and labeled with expected skills. Their metrics are regression checks for those samples, not a claim of general extraction accuracy. Java tests do not replace testing against a provisioned MySQL instance or a real browser deployment.

## Current limitations

- Skill extraction uses a maintained alias vocabulary and rule-based section detection; it is not a trained ML model.
- Python NLP is optional at runtime because Java fallback extraction is retained; the fallback may identify fewer variations.
- Recommendation CGPA is supplied as a query parameter and is not a verified student-profile value. Application submission does not enforce job CGPA eligibility.
- Resume text is extracted and stored by the backend; protect database backups and access accordingly.
- Python service requests are local/private and unauthenticated. Keep the service bound to loopback or protect it with deployment network controls.
- The repository does not provision MySQL tables. A compatible database must exist before starting the application.
- The project has automated Java and Python tests, but no documented browser automation or live MySQL integration suite.

## Future enhancements

- Add versioned database migrations and documented local/deployment provisioning.
- Add integration tests against a disposable MySQL instance and browser end-to-end tests.
- Persist and verify student CGPA before treating eligibility as authoritative; enforce the intended eligibility policy during application submission.
- Add service-to-service authentication and deployment support for private Python networking.
- Add resume privacy controls such as retention/deletion policy and minimize extracted text in responses.
- Add login throttling, monitoring, and deployment health checks.
- Evaluate extraction against a larger, diverse, consented and privacy-safe labeled dataset before introducing statistical NLP.

## Security and privacy

Never commit real credentials, BCrypt hashes, resume files, session cookies, CSRF tokens, or private student information. Keep database and NLP services private, use HTTPS in deployment, and store environment secrets in a protected secrets manager or local environment configuration.


## Proposed fresh-install MySQL schema

`database/schema_fresh_install.sql` is a proposed schema for a **new, empty database only**. It is not a migration and must not be applied to an existing Smart Placement Assistant database. The current configured database was not inspected, and this proposal is not claimed to match it.

The SQL uses InnoDB, utf8mb4, primary keys, email and student/job uniqueness, student/job foreign keys, and indexes for common student resume/application lookups. Its CHECK constraints require MySQL 8.0.16 or newer. It creates tables in the currently mapped names: `students`, `jobs`, `resumes`, and `applications`. It creates no database and inserts no records.

### Test the schema safely

1. Start a disposable MySQL 8.0.16+ instance or use a newly created empty database with a name distinct from any existing project database. Do not point these steps at the existing database.
2. Create a new, uniquely named empty database. For example, in a MySQL client connected to the disposable instance:

   ```sql
   CREATE DATABASE smart_placement_assistant_fresh_test
       CHARACTER SET utf8mb4
       COLLATE utf8mb4_unicode_ci;
   ```

3. Import the SQL file while that new database is selected. For example, from a shell with the MySQL client installed:

   ```sh
   mysql --host=localhost --user=YOUR_DB_USER --password --database=smart_placement_assistant_fresh_test < database/schema_fresh_install.sql
   ```

   The client prompts for the password; do not place it in the command or documentation. In MySQL Workbench, select the newly created empty database, open the SQL file, and execute it there.
4. Point the application only at this disposable database by setting `DB_URL` to `jdbc:mysql://localhost:3306/smart_placement_assistant_fresh_test`, and configure `DB_USERNAME` and `DB_PASSWORD` for a least-privilege test account.
5. Start Spring Boot with the existing `ddl-auto=validate` setting. A successful startup is a useful mapping check, but it does not replace checking foreign keys, unique constraints, and indexes in MySQL metadata.
6. Run database-backed smoke or integration tests only against the disposable instance. The current Maven suite primarily uses mocks and does not validate this SQL file against MySQL.

### Schema assumptions and compatibility notes

- The API accepts an omitted graduation year, but `Student.graduationYear` and `StudentResponse.graduationYear` are Java primitive `int` values. Registration therefore leaves the field at `0`; this proposal uses `NOT NULL DEFAULT 0` to preserve that behavior. True SQL NULL support would require changing the Java model and response to nullable `Integer` values.
- Minimum job CGPA is `DECIMAL(3,2)`, matching `Job.minimumCgpa` and the request validation maximum of 9.99. A minimum of 10.00 cannot be represented by the current application mapping.
- Job description and required skills use MySQL `TEXT`, as declared by the entity mappings; requests exceeding that type's capacity may fail at persistence time because the request model does not declare a corresponding maximum length.
- Foreign keys and the unique student/job application constraint are proposed for this fresh schema. They are not confirmed to exist in any current database. RESTRICT delete behavior preserves referenced records.
- The Java entities store foreign-key IDs as scalar fields rather than JPA relationships. Database foreign keys can still enforce integrity, but `ddl-auto=validate` should not be treated as proof that all constraints and indexes exist.
- MySQL `TIMESTAMP` applies server/session time-zone conversion, while the Java fields use `LocalDateTime`. Keep MySQL and application time-zone settings consistent and verify timestamp behavior in the disposable integration test.
