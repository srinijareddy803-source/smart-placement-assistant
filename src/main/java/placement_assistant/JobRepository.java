package placement_assistant;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, Integer> {

    long countByJobTypeIgnoreCase(String jobType);

    List<Job> findByJobTypeIgnoreCase(String jobType);

    List<Job> findByCompanyNameContainingIgnoreCaseOrJobRoleContainingIgnoreCase(
            String companyName, String jobRole);
}
