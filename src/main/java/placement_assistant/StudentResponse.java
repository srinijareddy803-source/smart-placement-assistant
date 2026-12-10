package placement_assistant;

public record StudentResponse(
        int studentId,
        String fullName,
        String email,
        String degree,
        int graduationYear) {

    public static StudentResponse from(Student student) {
        return new StudentResponse(
                student.getStudentId(),
                student.getFullName(),
                student.getEmail(),
                student.getDegree(),
                student.getGraduationYear());
    }
}
