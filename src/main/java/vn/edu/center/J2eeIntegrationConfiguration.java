package vn.edu.center;

import java.time.LocalDate;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.center.finance.*;
import vn.edu.center.notice.NoticeAssignments;
import vn.edu.center.staff.*;
import vn.edu.center.teaching.*;

@Configuration
class J2eeIntegrationConfiguration {
    @Bean
    TeachingAccess staffTeachingAccess(StaffDirectory staff,StaffAssignments assignments,JdbcTemplate db) {
        return new TeachingAccess() {
            public String username() {
                var a=SecurityContextHolder.getContext().getAuthentication();
                return a==null || !a.isAuthenticated() ? null : a.getName();
            }
            private boolean role(String username,String role) {
                return username!=null && staff.find(username)
                    .filter(StaffDirectory.Account::enabled).filter(u->role.equals(u.role())).isPresent();
            }
            public boolean isAdmin() { return role(username(),"ADMIN"); }
            public boolean isAssignedTeacher(String name,long classId) { return assignments.assigned(classId,name); }
            public boolean isTeacher(String name) { return role(name,"TEACHER"); }
            public boolean isAssistant(String name) { return role(name,"ASSISTANT"); }
            public boolean represents(long enrollmentId) { return false; } // The submission has staff accounts only.
            public boolean isActive(long enrollmentId,LocalDate date) {
                return !db.queryForList("""
                    select id from enrollments where id=? and start_date<=? and (end_date is null or end_date>=?)
                    """,Long.class,enrollmentId,date,date).isEmpty();
            }
        };
    }

    @Bean NoticeAssignments noticeAssignments(StaffAssignments assignments) { return assignments::assigned; }

    @Bean LessonCompletion postFinanceDelivery(FinanceService finance) { return finance::recordDeliveredLesson; }

    @Bean FinanceRoster datedFinanceRoster(JdbcTemplate db) {
        return new FinanceRoster() {
            public Set<Long> activeEnrollmentIds(long classId,LocalDate date) {
                return Set.copyOf(db.queryForList("""
                    select id from enrollments where study_class_id=? and start_date<=?
                        and (end_date is null or end_date>=?)
                    """,Long.class,classId,date,date));
            }
            public boolean isOneToOne(long classId) {
                return db.queryForList("select one_to_one from study_classes where id=?",Boolean.class,classId)
                    .stream().anyMatch(Boolean.TRUE::equals);
            }
        };
    }
}
