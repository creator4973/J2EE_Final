package vn.edu.center.directory;

import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.center.domain.*;

@Service
public class RosterService {
    private final JdbcClient db;
    private final StudentRepository students;
    private final StudyClassRepository classes;
    private final EnrollmentRepository enrollments;
    RosterService(JdbcClient db, StudentRepository students, StudyClassRepository classes, EnrollmentRepository enrollments) {
        this.db=db;this.students=students;this.classes=classes;this.enrollments=enrollments;
    }

    @Transactional
    public void enroll(long studentId,long classId,LocalDate start,LocalDate end) {
        if (end!=null && end.isBefore(start)) throw new IllegalArgumentException("Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        StudyClass target=lockClass(classId);
        if (target.isOneToOne()) {
            long count=db.sql("SELECT COUNT(*) FROM enrollments WHERE study_class_id=:c AND start_date<=:e AND (end_date IS NULL OR end_date>=:s)")
                .param("c",classId).param("e",end==null?LocalDate.of(9999,12,31):end).param("s",start).query(Long.class).single();
            if(count>0) throw new IllegalArgumentException("Lớp 1:1 đã có học viên trong khoảng thời gian này.");
        }
        var student=students.findById(studentId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy học viên."));
        enrollments.saveAndFlush(new Enrollment(student,target,start,end));
    }

    @Transactional
    public void end(long enrollmentId,LocalDate end) {
        Enrollment enrollment=enrollments.findById(enrollmentId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy ghi danh."));
        lockClass(enrollment.getStudyClass().getId());
        if (enrollment.getEndDate()!=null && end.isAfter(enrollment.getEndDate()))
            throw new IllegalArgumentException("Ngày kết thúc đã lưu không được kéo dài ở đây.");
        enrollment.setEndDate(end);
    }

    @Transactional
    void saveClass(Long id,String code,String name,int grade,boolean oneToOne) {
        var studyClass=id==null ? new StudyClass(code,name) : lockClass(id);
        if (id!=null && oneToOne!=studyClass.isOneToOne() &&
            db.sql("SELECT COUNT(*) FROM enrollments WHERE study_class_id=:c").param("c",id).query(Long.class).single()>0)
            throw new IllegalArgumentException("Không đổi loại lớp khi đã có học viên ghi danh.");
        studyClass.update(code,name); studyClass.configure(grade,oneToOne); classes.saveAndFlush(studyClass);
    }

    private StudyClass lockClass(long id) {
        return db.sql("SELECT id FROM study_classes WHERE id=:c FOR UPDATE").param("c",id).query(Long.class)
            .optional().flatMap(classes::findById).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lớp học."));
    }
}
