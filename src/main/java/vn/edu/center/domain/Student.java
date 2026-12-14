package vn.edu.center.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "students")
public class Student {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String code;

    @Column(nullable = false, length = 80)
    private String fullName;

    protected Student() {}

    public Student(String code, String fullName) {
        update(code, fullName);
    }

    public void update(String code, String fullName) {
        this.code = code.strip().toUpperCase(java.util.Locale.ROOT);
        this.fullName = fullName.strip();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getFullName() { return fullName; }
}
