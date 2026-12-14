package vn.edu.center.finance;

import jakarta.servlet.http.HttpServletRequest;

/** Optional adapter for applications using their own authenticated session. */
@FunctionalInterface
public interface FinanceAccess {
    boolean isAdmin(HttpServletRequest request);
}
