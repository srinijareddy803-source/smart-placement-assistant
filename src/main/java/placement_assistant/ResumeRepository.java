package placement_assistant;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeRepository extends JpaRepository<Resume, Integer> {

    List<Resume> findAllByStudentIdOrderByUploadedAtDescResumeIdDesc(Integer studentId);

    Optional<Resume> findFirstByStudentIdOrderByUploadedAtDescResumeIdDesc(Integer studentId);

    Optional<Resume> findByResumeIdAndStudentId(Integer resumeId, Integer studentId);
}
