package placement_assistant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ResumeControllerTests {

    private StudentRepository studentRepository;
    private ResumeRepository resumeRepository;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        ResumeService service = new ResumeService(
                studentRepository, resumeRepository, new PdfTextExtractor(), 10L * 1024 * 1024);
        mockMvc = MockMvcBuilders.standaloneSetup(new ResumeController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void uploadExtractsPdfTextAndAssociatesResumeWithStudent() throws Exception {
        when(studentRepository.existsById(5)).thenReturn(true);
        when(resumeRepository.save(any(Resume.class))).thenAnswer(invocation -> {
            Resume resume = invocation.getArgument(0);
            resume.setResumeId(23);
            resume.setUploadedAt(LocalDateTime.of(2026, 1, 1, 10, 0));
            return resume;
        });

        mockMvc.perform(multipart("/api/students/5/resumes")
                        .file(pdfFile("my-resume.pdf", pdfWithText("Java Spring experience"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resumeId").value(23))
                .andExpect(jsonPath("$.studentId").value(5))
                .andExpect(jsonPath("$.fileName").value("my-resume.pdf"))
                .andExpect(jsonPath("$.extractedText").doesNotExist());

        verify(resumeRepository).save(argThat(resume ->
                resume.getStudentId() == 5
                        && "my-resume.pdf".equals(resume.getFileName())
                        && resume.getExtractedText().contains("Java Spring experience")));
    }

    @Test
    void uploadRejectsNonPdfAndMalformedPdf() throws Exception {
        when(studentRepository.existsById(5)).thenReturn(true);

        mockMvc.perform(multipart("/api/students/5/resumes")
                        .file(pdfFile("resume.txt", pdfWithText("Some text"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only PDF files are accepted"));

        mockMvc.perform(multipart("/api/students/5/resumes")
                        .file(pdfFile("resume.pdf", "not a PDF".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Uploaded file is not a PDF"));

        verify(resumeRepository, never()).save(any(Resume.class));
    }

    @Test
    void uploadRejectsEmptyOversizedAndTextlessPdfs() throws Exception {
        when(studentRepository.existsById(5)).thenReturn(true);

        mockMvc.perform(multipart("/api/students/5/resumes")
                        .file(pdfFile("empty.pdf", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A non-empty PDF file is required"));

        byte[] tooLarge = new byte[10 * 1024 * 1024 + 1];
        mockMvc.perform(multipart("/api/students/5/resumes")
                        .file(pdfFile("large.pdf", tooLarge)))
                .andExpect(status().isPayloadTooLarge());

        mockMvc.perform(multipart("/api/students/5/resumes")
                        .file(pdfFile("image-only.pdf", pdfWithText(""))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        "PDF contains no extractable text; image-only PDFs are not supported"));
    }

    @Test
    void uploadAndRetrievalRejectUnknownStudentsOrResumes() throws Exception {
        when(studentRepository.existsById(404)).thenReturn(false);
        when(resumeRepository.findByResumeIdAndStudentId(77, 5)).thenReturn(Optional.empty());

        mockMvc.perform(multipart("/api/students/404/resumes")
                        .file(pdfFile("my-resume.pdf", pdfWithText("Text"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student not found"));

        mockMvc.perform(get("/api/students/5/resumes/77"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Resume not found for this student"));
    }

    @Test
    void retrievalListsAndReturnsResumesForStudent() throws Exception {
        when(studentRepository.existsById(5)).thenReturn(true);
        when(resumeRepository.findAllByStudentIdOrderByUploadedAtDescResumeIdDesc(5))
                .thenReturn(List.of(resume(23, 5, "my-resume.pdf", "Extracted resume text")));
        when(resumeRepository.findByResumeIdAndStudentId(23, 5))
                .thenReturn(Optional.of(resume(23, 5, "my-resume.pdf", "Extracted resume text")));

        mockMvc.perform(get("/api/students/5/resumes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].studentId").value(5))
                .andExpect(jsonPath("$[0].extractedText").doesNotExist());

        mockMvc.perform(get("/api/students/5/resumes/23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumeId").value(23))
                .andExpect(jsonPath("$.extractedText").doesNotExist());
    }

    @Test
    void missingMultipartFileReturnsReadableError() throws Exception {
        mockMvc.perform(multipart("/api/students/5/resumes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Multipart request must include a file part named 'file'"));
    }

    private MockMultipartFile pdfFile(String fileName, byte[] bytes) {
        return new MockMultipartFile("file", fileName, "application/pdf", bytes);
    }

    private byte[] pdfWithText(String text) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            if (!text.isEmpty()) {
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(50, 700);
                    content.showText(text);
                    content.endText();
                }
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private Resume resume(int resumeId, int studentId, String fileName, String text) {
        Resume resume = new Resume();
        resume.setResumeId(resumeId);
        resume.setStudentId(studentId);
        resume.setFileName(fileName);
        resume.setExtractedText(text);
        resume.setResumeScore(new BigDecimal("0.00"));
        resume.setUploadedAt(LocalDateTime.of(2026, 1, 1, 10, 0));
        return resume;
    }
}
