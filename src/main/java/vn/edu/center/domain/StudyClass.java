package vn.edu.center.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "study_classes")
public class StudyClass {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    private Integer grade;

    @Column(nullable = false)
    private boolean oneToOne;

    protected StudyClass() {}

    public StudyClass(String code, String name) {
        update(code, name);
    }

    public void update(String code, String name) {
        this.code = code.strip().toUpperCase(java.util.Locale.ROOT);
        this.name = name.strip();
    }

    public void configure(Integer grade, boolean oneToOne) {
        if (grade != null && (grade < 1 || grade > 12)) throw new IllegalArgumentException("Khối không hợp lệ.");
        this.grade = grade;
        this.oneToOne = oneToOne;
    }

    public Integer getGrade() { return grade; }
    public boolean isOneToOne() { return oneToOne; }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
