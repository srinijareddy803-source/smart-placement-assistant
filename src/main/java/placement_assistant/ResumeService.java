package placement_assistant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ResumeService {

    private static final int PDF_HEADER_SEARCH_LENGTH = 1024;

    private final StudentRepository studentRepository;
    private final ResumeRepository resumeRepository;
    private final PdfTextExtractor pdfTextExtractor;
    private final long maxFileSizeBytes;

    public ResumeService(
            StudentRepository studentRepository,
            ResumeRepository resumeRepository,
            PdfTextExtractor pdfTextExtractor,
            @Value("${app.resume.max-file-size-bytes:10485760}") long maxFileSizeBytes) {
        this.studentRepository = studentRepository;
        this.resumeRepository = resumeRepository;
        this.pdfTextExtractor = pdfTextExtractor;
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    public ResumeResponse upload(Integer studentId, MultipartFile file) {
        validateId(studentId, "Student");
        if (!studentRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A non-empty PDF file is required");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Resume PDF must be 10 MB or smaller");
        }

        String fileName = safeFileName(file.getOriginalFilename());
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PDF files are accepted");
        }
        if (fileName.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File name must be at most 255 characters");
        }

        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read the uploaded PDF");
        }
        if (!hasPdfSignature(fileBytes)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded file is not a PDF");
        }

        String extractedText = pdfTextExtractor.extractText(fileBytes);
        Resume resume = new Resume();
        resume.setStudentId(studentId);
        resume.setFileName(fileName);
        resume.setExtractedText(extractedText);
        return ResumeResponse.from(resumeRepository.save(resume));
    }

    public List<ResumeResponse> getStudentResumes(Integer studentId) {
        validateId(studentId, "Student");
        if (!studentRepository.existsById(studentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        return resumeRepository.findAllByStudentIdOrderByUploadedAtDescResumeIdDesc(studentId)
                .stream().map(ResumeResponse::from).toList();
    }

    public ResumeResponse getStudentResume(Integer studentId, Integer resumeId) {
        validateId(studentId, "Student");
        validateId(resumeId, "Resume");
        return resumeRepository.findByResumeIdAndStudentId(resumeId, studentId)
                .map(ResumeResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resume not found for this student"));
    }

    private void validateId(Integer id, String label) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID must be a positive integer");
        }
    }

    private String safeFileName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded PDF must have a file name");
        }
        String normalized = originalName.replace('\\', '/');
        String fileName = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        if (fileName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded PDF must have a file name");
        }
        return fileName;
    }

    private boolean hasPdfSignature(byte[] bytes) {
        byte[] signature = "%PDF-".getBytes(StandardCharsets.US_ASCII);
        int searchEnd = Math.min(bytes.length - signature.length, PDF_HEADER_SEARCH_LENGTH);
        for (int index = 0; index <= searchEnd; index++) {
            boolean matches = true;
            for (int signatureIndex = 0; signatureIndex < signature.length; signatureIndex++) {
                if (bytes[index + signatureIndex] != signature[signatureIndex]) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return true;
            }
        }
        return false;
    }
}
