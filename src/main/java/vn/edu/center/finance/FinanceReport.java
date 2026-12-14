package vn.edu.center.finance;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToLongFunction;

@Service
public class FinanceReport {
    private final JdbcTemplate db;

    public FinanceReport(JdbcTemplate db) {
        this.db = db;
    }

    public record Plan(long enrollmentId, String studentCode, String studentName, String classCode,
                       String className, String mode, Long amount) {}

    public record Charge(long id, long enrollmentId, String studentCode, String studentName, String classCode,
                         LocalDate date, String mode, Long lessonId, long amount, long paid, UUID requestId) {
        public long balance() { return amount - paid; }
    }

    public record Receipt(long id, long chargeId, String studentCode, String studentName, LocalDate date, long amount) {}
    public record Rate(String teacher, long amount) {}
    public record Wage(long lessonId, String classCode, String teacher, LocalDate date, long amount, LocalDate paidDate) {}
    public record Expense(long id, String description, LocalDate date, long amount, LocalDate paidDate) {}

    public record Stats(BigInteger billed, BigInteger collected, BigInteger earned, BigInteger wagesPaid,
                        BigInteger incurred, BigInteger expensesPaid, BigInteger outstanding, BigInteger unpaidWages,
                        BigInteger unpaidExpenses) {
        public BigInteger costs() { return earned.add(incurred); }
        public BigInteger cashFlow() { return collected.subtract(wagesPaid).subtract(expensesPaid); }
    }

    public record Dashboard(List<Plan> plans, List<Charge> charges, List<Receipt> receipts, List<Rate> rates,
                            List<Wage> wages, List<Expense> expenses, Stats stats) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard dashboard(YearMonth month) {
        var plans = db.query("""
                select e.id, s.code, s.full_name, c.code, c.name, p.mode, p.amount
                from enrollments e join students s on e.student_id = s.id
                join study_classes c on e.study_class_id = c.id
                left join finance_plans p on p.enrollment_id = e.id
                order by c.code, s.code
                """, (rs, i) -> new Plan(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getString(6), rs.getObject(7, Long.class)));
        var charges = db.query("""
                select b.id, e.id, s.code, s.full_name, c.code, b.charged_on, b.mode, b.lesson_id,
                       b.amount, coalesce(r.paid, 0)
                from finance_charges b join enrollments e on b.enrollment_id = e.id
                join students s on e.student_id = s.id join study_classes c on e.study_class_id = c.id
                left join (select charge_id, sum(amount) as paid from finance_receipts group by charge_id) r
                    on r.charge_id = b.id
                order by b.charged_on desc, b.id desc
                """, (rs, i) -> new Charge(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getObject(6, LocalDate.class), rs.getString(7), rs.getObject(8, Long.class),
                rs.getLong(9), rs.getLong(10), UUID.randomUUID()));
        var receipts = db.query("""
                select r.id, r.charge_id, s.code, s.full_name, r.received_on, r.amount
                from finance_receipts r join finance_charges b on r.charge_id = b.id
                join enrollments e on b.enrollment_id = e.id join students s on e.student_id = s.id
                order by r.received_on desc, r.id desc
                """, (rs, i) -> new Receipt(rs.getLong(1), rs.getLong(2), rs.getString(3),
                rs.getString(4), rs.getObject(5, LocalDate.class), rs.getLong(6)));
        var rates = db.query("select teacher, amount from finance_teacher_rates order by teacher",
                (rs, i) -> new Rate(rs.getString(1), rs.getLong(2)));
        var wages = db.query("""
                select w.lesson_id, c.code, w.teacher, w.earned_on, w.amount, w.paid_on
                from finance_wages w join study_classes c on w.study_class_id = c.id
                order by w.earned_on desc, w.lesson_id desc
                """, (rs, i) -> new Wage(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getObject(4, LocalDate.class), rs.getLong(5), rs.getObject(6, LocalDate.class)));
        var expenses = db.query("""
                select id, description, incurred_on, amount, paid_on
                from finance_expenses order by incurred_on desc, id desc
                """, (rs, i) -> new Expense(rs.getLong(1), rs.getString(2),
                rs.getObject(3, LocalDate.class), rs.getLong(4), rs.getObject(5, LocalDate.class)));

        // Flows follow their own event dates. Open balances always span the full ledger.
        var stats = new Stats(
                sum(charges, month, Charge::date, Charge::amount),
                sum(receipts, month, Receipt::date, Receipt::amount),
                sum(wages, month, Wage::date, Wage::amount),
                sum(wages, month, Wage::paidDate, Wage::amount),
                sum(expenses, month, Expense::date, Expense::amount),
                sum(expenses, month, Expense::paidDate, Expense::amount),
                sum(charges, null, Charge::date, Charge::balance),
                sum(wages, null, Wage::date, w -> w.paidDate() == null ? w.amount() : 0),
                sum(expenses, null, Expense::date, e -> e.paidDate() == null ? e.amount() : 0));
        return new Dashboard(plans, charges, receipts, rates, wages, expenses, stats);
    }

    private static <T> BigInteger sum(List<T> rows, YearMonth month, Function<T, LocalDate> dateOf,
                                      ToLongFunction<T> amountOf) {
        BigInteger total = BigInteger.ZERO;
        for (T row : rows) {
            LocalDate date = dateOf.apply(row);
            if (date != null && (month == null || month.equals(YearMonth.from(date)))) {
                total = total.add(BigInteger.valueOf(amountOf.applyAsLong(row)));
            }
        }
        return total;
    }
}
