package vn.edu.center.finance;

/** User-facing validation failures that should roll back the enclosing operation. */
public class FinanceException extends IllegalArgumentException {
    FinanceException(String message) {
        super(message);
    }
}
