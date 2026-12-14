package vn.edu.center.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    boolean existsByStudentIdAndStudyClassId(Long studentId, Long studyClassId);
    List<Enrollment> findByStudyClassIdOrderByIdAsc(Long studyClassId);
    boolean existsByStudentId(Long studentId);
    boolean existsByStudyClassId(Long studyClassId);
}
