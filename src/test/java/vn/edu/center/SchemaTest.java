package vn.edu.center;

import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.center.domain.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MySqlTestSchema
@SpringBootTest
@Transactional
class SchemaTest {
    @Autowired DataSource dataSource;
    @Autowired StudentRepository students;
    @Autowired StudyClassRepository classes;
    @Autowired EnrollmentRepository enrollments;

    @Test
    void databaseRejectsTheSameStudentAndClassPair() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("MySQL");
            assertThat(connection.getCatalog()).matches("j2eetest[a-f0-9]{32}");
        }
        Student student = students.save(new Student("HV01", "Trần Minh Anh"));
        StudyClass group = classes.save(new StudyClass("L01", "Tiếng Anh 7"));
        enrollments.saveAndFlush(new Enrollment(student, group));
        assertThatThrownBy(() -> enrollments.saveAndFlush(new Enrollment(student, group)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
