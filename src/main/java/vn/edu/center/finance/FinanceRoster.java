package vn.edu.center.finance;

import java.time.LocalDate;
import java.util.Set;

/** Adapter to the center's dated enrollments and explicit one-to-one class type. */
public interface FinanceRoster {
    Set<Long> activeEnrollmentIds(long classId, LocalDate date);
    boolean isOneToOne(long classId);
}
