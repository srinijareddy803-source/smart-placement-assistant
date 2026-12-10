package placement_assistant;

import java.util.Map;

public record AdminDashboardStatsResponse(
        long totalStudents,
        long totalJobs,
        long itJobs,
        long coreJobs,
        long totalApplications,
        Map<String, Long> applicationsByStatus) { }
