package vn.edu.center.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "completions")
public class Completion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "homework_id", nullable = false)
    private Homework homework;

    @ManyToOne(optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    protected Completion() {}

    public Completion(Homework homework, Enrollment enrollment) {
        Long classId = homework.getStudyClass().getId();
        if (classId == null || !classId.equals(enrollment.getStudyClass().getId())) {
            throw new IllegalArgumentException("Học viên không thuộc lớp được giao bài.");
        }
        this.homework = homework;
        this.enrollment = enrollment;
    }

    public Long getId() { return id; }
    public Homework getHomework() { return homework; }
    public Enrollment getEnrollment() { return enrollment; }
}
