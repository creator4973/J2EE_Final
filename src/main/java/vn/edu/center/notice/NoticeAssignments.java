package vn.edu.center.notice;

/** Adapt the center's staff assignment lookup. The username comes from the authenticated principal. */
@FunctionalInterface
public interface NoticeAssignments {
    boolean assigned(long classId, String username);
}
