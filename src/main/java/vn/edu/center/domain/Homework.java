package vn.edu.center.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "homework")
public class Homework {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "study_class_id", nullable = false)
    private StudyClass studyClass;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false)
    private LocalDate dueDate;

    protected Homework() {}

    public Homework(StudyClass studyClass, String title, LocalDate dueDate) {
        this.studyClass = studyClass;
        this.title = title.strip();
        this.dueDate = dueDate;
    }

    public Long getId() { return id; }
    public StudyClass getStudyClass() { return studyClass; }
    public String getTitle() { return title; }
    public LocalDate getDueDate() { return dueDate; }
}
