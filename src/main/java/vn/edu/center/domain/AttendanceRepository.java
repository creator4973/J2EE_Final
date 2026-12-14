package vn.edu.center.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    Optional<Attendance> findByEnrollmentIdAndLessonDate(Long enrollmentId, LocalDate lessonDate);
    List<Attendance> findByEnrollmentStudyClassIdAndLessonDate(Long studyClassId, LocalDate lessonDate);
    boolean existsByEnrollmentId(Long enrollmentId);
}
