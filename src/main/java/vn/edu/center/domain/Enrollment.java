package vn.edu.center.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.ZoneId;

@Entity
@Table(name = "enrollments")
public class Enrollment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(optional = false)
    @JoinColumn(name = "study_class_id", nullable = false)
    private StudyClass studyClass;

    @Column(nullable = false)
    private LocalDate startDate;
    private LocalDate endDate;

    protected Enrollment() {}

    public Enrollment(Student student, StudyClass studyClass) {
        this(student,studyClass,LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")),null);
    }

    public Enrollment(Student student, StudyClass studyClass, LocalDate start, LocalDate end) {
        this.student = student;
        this.studyClass = studyClass;
        this.startDate = java.util.Objects.requireNonNull(start);
        setEndDate(end);
    }

    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public boolean isActiveOn(LocalDate date) {
        return !date.isBefore(startDate) && (endDate == null || !date.isAfter(endDate));
    }
    public void setEndDate(LocalDate end) {
        if (end != null && end.isBefore(startDate))
            throw new IllegalArgumentException("Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        this.endDate = end;
    }

    public Long getId() { return id; }
    public Student getStudent() { return student; }
    public StudyClass getStudyClass() { return studyClass; }
}
