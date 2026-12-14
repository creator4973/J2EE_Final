package vn.edu.center.teaching;

import java.time.LocalDate;

/** Root supplies the authenticated actor, class assignments and dated enrollment scope. */
public interface TeachingAccess {
    String username();
    boolean isAdmin();
    boolean isAssignedTeacher(String username, long classId);
    boolean isTeacher(String username);
    boolean isAssistant(String username);
    /** True for the student or a linked guardian allowed to act on this enrollment. */
    boolean represents(long enrollmentId);
    boolean isActive(long enrollmentId, LocalDate date);
}
