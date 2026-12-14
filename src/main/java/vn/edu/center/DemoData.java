package vn.edu.center;

import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.center.domain.*;

@Component
@ConditionalOnProperty(name = "center.seed", havingValue = "true", matchIfMissing = true)
class DemoData implements ApplicationRunner {
    private final StudentRepository students;
    private final StudyClassRepository classes;
    private final EnrollmentRepository enrollments;
    private final AttendanceRepository attendance;
    private final HomeworkRepository homework;
    private final CompletionRepository completions;

    DemoData(StudentRepository students, StudyClassRepository classes, EnrollmentRepository enrollments,
             AttendanceRepository attendance, HomeworkRepository homework, CompletionRepository completions) {
        this.students = students;
        this.classes = classes;
        this.enrollments = enrollments;
        this.attendance = attendance;
        this.homework = homework;
        this.completions = completions;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (students.count() != 0 || classes.count() != 0) return;
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        StudyClass english = new StudyClass("ANH-07", "Tiếng Anh 7");
        english.configure(7, false);
        classes.save(english);
        StudyClass math = new StudyClass("TOAN-08", "Toán 8");
        math.configure(8, false);
        classes.save(math);
        Student an = students.save(new Student("HV01", "Nguyễn Minh An"));
        Student ha = students.save(new Student("HV02", "Lê Ngọc Hà"));
        Student lam = students.save(new Student("HV03", "Trần Gia Lâm"));
        Enrollment first = enrollments.save(new Enrollment(an, english));
        Enrollment second = enrollments.save(new Enrollment(ha, english));
        enrollments.save(new Enrollment(lam, math));
        attendance.save(new Attendance(first, today, true));
        attendance.save(new Attendance(second, today, false));
        Homework task = homework.save(new Homework(english, "Viết 5 câu giới thiệu bản thân", today.plusDays(2)));
        homework.save(new Homework(math, "Giải bài tập về đa thức", today.plusDays(3)));
        completions.save(new Completion(task, first));
    }
}
