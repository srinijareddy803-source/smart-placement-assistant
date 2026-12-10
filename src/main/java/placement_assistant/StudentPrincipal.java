package placement_assistant;

import java.io.Serializable;

public record StudentPrincipal(int studentId, String email) implements Serializable { }
