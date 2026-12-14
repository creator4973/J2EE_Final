package vn.edu.center.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "attendance")
public class Attendance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Column(nullable = false)
    private LocalDate lessonDate;

    @Column(nullable = false)
    private boolean present;

    protected Attendance() {}

    public Attendance(Enrollment enrollment, LocalDate lessonDate, boolean present) {
        this.enrollment = enrollment;
        this.lessonDate = lessonDate;
        this.present = present;
    }

    public void setPresent(boolean present) {
        this.present = present;
    }

    public Long getId() { return id; }
    public Enrollment getEnrollment() { return enrollment; }
    public LocalDate getLessonDate() { return lessonDate; }
    public boolean isPresent() { return present; }
}
