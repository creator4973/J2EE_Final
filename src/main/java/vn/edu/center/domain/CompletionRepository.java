package vn.edu.center.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CompletionRepository extends JpaRepository<Completion, Long> {
    Optional<Completion> findByHomeworkIdAndEnrollmentId(Long homeworkId, Long enrollmentId);
    List<Completion> findByHomeworkId(Long homeworkId);
    boolean existsByEnrollmentId(Long enrollmentId);
}
