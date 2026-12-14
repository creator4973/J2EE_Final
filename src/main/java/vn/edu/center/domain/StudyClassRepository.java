package vn.edu.center.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyClassRepository extends JpaRepository<StudyClass, Long> {
    boolean existsByCode(String code);
}
