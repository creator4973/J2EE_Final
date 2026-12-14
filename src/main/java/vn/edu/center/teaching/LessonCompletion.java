package vn.edu.center.teaching;

import java.time.LocalDate;

/** Called synchronously in the lesson transaction. Join it and throw on failure. */
@FunctionalInterface
public interface LessonCompletion {
    void complete(long lessonId, long classId, String actualTeacherUsername, LocalDate localDate);
}
