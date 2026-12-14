package vn.edu.center.finance;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class FinanceService {
    static final ZoneId LOCAL_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate db;
    private final FinanceRoster roster;

    public FinanceService(JdbcTemplate db, ObjectProvider<FinanceRoster> roster) {
        this.db = db;
        this.roster = roster.getIfAvailable(() -> new FinanceRoster() {
            // Undated baseline: a LESSON plan requires exactly one student in the class.
            public Set<Long> activeEnrollmentIds(long classId, LocalDate date) {
                return Set.copyOf(db.queryForList("select id from enrollments where study_class_id = ?",
                        Long.class, classId));
            }

            public boolean isOneToOne(long classId) {
                return db.queryForObject("select count(*) from enrollments where study_class_id = ?",
                        Long.class, classId) == 1;
            }
        });
    }

    public void setPlan(long enrollmentId, String mode, long amount) {
        checkAmount(amount);
        if (mode == null || !List.of("COURSE", "MONTH", "LESSON").contains(mode)) {
            throw new FinanceException("Hình thức thu học phí không hợp lệ.");
        }
        long classId = enrollmentClass(enrollmentId);
        if ("LESSON".equals(mode) && !roster.isOneToOne(classId)) {
            throw new FinanceException("Học phí theo buổi chỉ áp dụng cho lớp 1:1.");
        }
        db.update("insert into finance_plans (enrollment_id, mode, amount) values (?, ?, ?) "
                + "on duplicate key update mode = ?, amount = ?",
                enrollmentId, mode, amount, mode, amount);
    }

    public void charge(long enrollmentId, LocalDate date, String expectedMode, long expectedAmount) {
        checkDate(date);
        long classId = enrollmentClass(enrollmentId);
        if (!roster.activeEnrollmentIds(classId, date).contains(enrollmentId)) {
            throw new FinanceException("Học viên chưa ghi danh hoặc đã nghỉ lớp vào ngày này.");
        }
        var plans = db.query("select mode, amount from finance_plans where enrollment_id = ? for update",
                (rs, i) -> new Plan(rs.getString(1), rs.getLong(2)), enrollmentId);
        if (plans.isEmpty()) throw new FinanceException("Hãy đặt mức học phí cho lượt ghi danh trước.");
        Plan plan = plans.getFirst();
        if ("LESSON".equals(plan.mode())) {
            throw new FinanceException("Học phí từng buổi chỉ được ghi khi hoàn thành buổi học 1:1.");
        }
        if (!plan.mode().equals(expectedMode) || plan.amount() != expectedAmount) {
            throw new FinanceException("Mức học phí đã thay đổi. Vui lòng kiểm tra lại trước khi lập học phí.");
        }
        // The generated billing key enforces one charge per course or local calendar month.
        db.update("insert into finance_charges (enrollment_id, charged_on, mode, amount) values (?, ?, ?, ?)",
                enrollmentId, date, plan.mode(), plan.amount());
    }

    private long enrollmentClass(long enrollmentId) {
        var ids = db.queryForList("select study_class_id from enrollments where id = ?", Long.class, enrollmentId);
        if (ids.isEmpty()) throw new FinanceException("Không tìm thấy lượt ghi danh.");
        return ids.getFirst();
    }

    public void receive(long chargeId, long amount, LocalDate date, UUID requestId) {
        checkAmount(amount);
        checkActualDate(date);
        checkRequest(requestId);
        // Serialize the balance check and insert, even for different request IDs.
        var charges = db.query("select amount, charged_on from finance_charges where id = ? for update",
                (rs, i) -> new Bill(rs.getLong(1), rs.getObject(2, LocalDate.class)), chargeId);
        if (charges.isEmpty()) throw new FinanceException("Không tìm thấy khoản học phí.");
        Bill bill = charges.getFirst();
        if (date.isBefore(bill.date())) throw new FinanceException("Ngày thu không được trước ngày ghi học phí.");
        var retries = db.query("select charge_id, amount, received_on from finance_receipts where request_id = ?",
                (rs, i) -> rs.getLong(1) == chargeId && rs.getLong(2) == amount
                        && date.equals(rs.getObject(3, LocalDate.class)), requestId.toString());
        if (alreadyProcessed(retries)) return;
        long paid = db.queryForObject("select coalesce(sum(amount), 0) from finance_receipts where charge_id = ?",
                Long.class, chargeId);
        if (amount > bill.amount() - paid) throw new FinanceException("Số tiền thu vượt quá số tiền còn phải thu.");
        db.update("insert into finance_receipts (charge_id, amount, received_on, request_id) values (?, ?, ?, ?)",
                chargeId, amount, date, requestId.toString());
    }

    public void setTeacherRate(String teacher, long amount) {
        checkAmount(amount);
        db.update("insert into finance_teacher_rates (teacher, amount) values (?, ?) "
                + "on duplicate key update amount = ?",
                teacherName(teacher), amount, amount);
    }

    /**
     * Called within the lesson completion transaction, never for a booking, absence or cancellation.
     * A wage also serves as the durable delivery marker, even if there is no per-lesson tuition.
     */
    public void recordDeliveredLesson(long lessonId, long classId, String actualTeacherUsername, LocalDate date) {
        if (lessonId <= 0) throw new FinanceException("Mã buổi học không hợp lệ.");
        String teacher = teacherName(actualTeacherUsername);
        checkActualDate(date);
        if (db.queryForList("select id from study_classes where id = ? for update", Long.class, classId).isEmpty()) {
            throw new FinanceException("Không tìm thấy lớp học.");
        }
        var existing = db.query("select study_class_id, teacher, earned_on from finance_wages where lesson_id = ?",
                (rs, i) -> classId == rs.getLong(1) && teacher.equals(rs.getString(2))
                        && date.equals(rs.getObject(3, LocalDate.class)), lessonId);
        if (!existing.isEmpty()) {
            if (existing.getFirst()) return;
            throw new FinanceException("Buổi học đã ghi nhận với lớp, ngày hoặc giáo viên khác.");
        }

        var rates = db.queryForList("select amount from finance_teacher_rates where teacher = ?", Long.class, teacher);
        if (rates.isEmpty()) throw new FinanceException("Hãy đặt đơn giá cho giáo viên thực dạy trước.");
        Set<Long> active = roster.activeEnrollmentIds(classId, date);
        var students = db.query("""
                select e.id, p.mode, p.amount from enrollments e
                left join finance_plans p on e.id = p.enrollment_id
                where e.study_class_id = ?
                """, (rs, i) -> new LessonFee(rs.getLong(1), rs.getString(2), rs.getObject(3, Long.class)), classId)
                .stream().filter(row -> active.contains(row.enrollmentId())).toList();
        boolean individual = roster.isOneToOne(classId);
        if (individual && students.size() != 1) {
            throw new FinanceException("Lớp 1:1 phải có đúng một học viên đang học vào ngày dạy.");
        }
        if (individual && students.getFirst().mode() == null) {
            throw new FinanceException("Hãy đặt mức học phí cho học viên lớp 1:1 trước khi hoàn thành buổi học.");
        }
        if (!individual && students.stream().anyMatch(row -> "LESSON".equals(row.mode()))) {
            throw new FinanceException("Học phí theo buổi chỉ áp dụng cho lớp 1:1.");
        }
        db.update("""
                insert into finance_wages (lesson_id, study_class_id, teacher, earned_on, amount)
                values (?, ?, ?, ?, ?)
                """, lessonId, classId, teacher, date, rates.getFirst());
        if (individual && "LESSON".equals(students.getFirst().mode())) {
            LessonFee fee = students.getFirst();
            db.update("""
                    insert into finance_charges (enrollment_id, charged_on, mode, lesson_id, amount)
                    values (?, ?, 'LESSON', ?, ?)
                    """, fee.enrollmentId(), date, lessonId, fee.amount());
        }
    }

    public void addExpense(String description, long amount, LocalDate date, UUID requestId) {
        checkAmount(amount);
        checkActualDate(date);
        checkRequest(requestId);
        String text = description == null ? "" : description.strip();
        if (text.isBlank() || text.length() > 200) {
            throw new FinanceException("Nhập nội dung khoản chi từ 1 đến 200 ký tự.");
        }
        var retries = db.query("select description, amount, incurred_on from finance_expenses where request_id = ?",
                (rs, i) -> text.equals(rs.getString(1)) && amount == rs.getLong(2)
                        && date.equals(rs.getObject(3, LocalDate.class)), requestId.toString());
        if (alreadyProcessed(retries)) return;
        db.update("""
                insert into finance_expenses (description, amount, incurred_on, request_id) values (?, ?, ?, ?)
                """, text, amount, date, requestId.toString());
    }

    public void payWage(long lessonId, LocalDate date) {
        checkActualDate(date);
        int changed = db.update("""
                update finance_wages set paid_on = ?
                where lesson_id = ? and paid_on is null and earned_on <= ?
                """, date, lessonId, date);
        if (changed != 1) throw new FinanceException("Kiểm tra buổi dạy, ngày trả và trạng thái tiền công.");
    }

    public void payExpense(long id, LocalDate date) {
        checkActualDate(date);
        int changed = db.update("""
                update finance_expenses set paid_on = ?
                where id = ? and paid_on is null and incurred_on <= ?
                """, date, id, date);
        if (changed != 1) throw new FinanceException("Kiểm tra khoản chi, ngày trả và trạng thái thanh toán.");
    }

    private static boolean alreadyProcessed(List<Boolean> matches) {
        if (matches.isEmpty()) return false;
        if (!matches.getFirst()) throw new FinanceException("Mã giao dịch đã được dùng cho nội dung khác.");
        return true;
    }

    private static void checkRequest(UUID id) {
        if (id == null) throw new FinanceException("Thiếu mã giao dịch.");
    }

    private static String teacherName(String teacher) {
        String name = teacher == null ? "" : teacher.strip();
        if (name.isBlank() || name.length() > 100) {
            throw new FinanceException("Nhập tên đăng nhập giáo viên từ 1 đến 100 ký tự.");
        }
        return name;
    }

    private static void checkAmount(long amount) {
        if (amount < 1 || amount > 999_999_999_999_999L) {
            throw new FinanceException("Số tiền phải là số nguyên dương, tối đa 15 chữ số.");
        }
    }

    private static void checkDate(LocalDate date) {
        if (date == null || date.getYear() < 1 || date.getYear() > 9999) {
            throw new FinanceException("Ngày không hợp lệ.");
        }
    }

    private static void checkActualDate(LocalDate date) {
        checkDate(date);
        if (date.isAfter(LocalDate.now(LOCAL_ZONE))) {
            throw new FinanceException("Ngày thực hiện không được ở tương lai.");
        }
    }

    private record Plan(String mode, long amount) {}
    private record LessonFee(long enrollmentId, String mode, Long amount) {}
    private record Bill(long amount, LocalDate date) {}
}
