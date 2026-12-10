package placement_assistant;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;

    public AdminDashboardController(AdminDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/students")
    public List<StudentResponse> students() {
        return dashboardService.listStudents();
    }

    @GetMapping("/students/{studentId}")
    public StudentResponse studentDetails(@PathVariable String studentId) {
        return dashboardService.studentDetails(parseId(studentId));
    }

    @GetMapping("/applications")
    public List<AdminApplicationResponse> applications(
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status) {
        return dashboardService.listApplications(company, role, status);
    }

    @GetMapping("/dashboard/stats")
    public AdminDashboardStatsResponse statistics() {
        return dashboardService.statistics();
    }

    private Integer parseId(String value) {
        try {
            int id = Integer.parseInt(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student ID must be a positive integer");
        }
    }
}
