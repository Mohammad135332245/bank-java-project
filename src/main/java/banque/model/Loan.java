package banque.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

// Represents an actual approved loan that the client has to pay back over time.
public class Loan {
    // These never change after the loan is created, so they are final.
    private final long id;
    private final Client client;
    private final CurrentAccount account;
    private final BigDecimal principal;
    // Not final because every time the client makes a payment, the remaining balance goes down.
    private BigDecimal remaining;
    private final BigDecimal annualRate;

    public Loan(long id, Client client, CurrentAccount account, BigDecimal principal, BigDecimal annualRate) {
        this.id = id;
        this.client = client;
        this.account = account;
        this.principal = principal;
        // At the start, the client still owes the full amount they borrowed.
        this.remaining = principal;
        this.annualRate = annualRate;
    }

    // Only remaining has a setter because it's the only field that isn't final.
    public long getId() { return id; }

    public Client getClient() { return client; }

    public CurrentAccount getAccount() { return account; }

    public BigDecimal getPrincipal() { return principal; }

    public BigDecimal getRemaining() { return remaining; }

    public void setRemaining(BigDecimal remaining) { this.remaining = remaining; }

    public BigDecimal getAnnualRate() { return annualRate; }

    // Duration of the loan in months (12 if not set).
    private int months = 12;

    public int getMonths() { return months; }

    public void setMonths(int months) { this.months = months; }

    // Monthly payment of the loan (annuity formula). annualRate is a decimal: 0.06 = 6 %.
    public BigDecimal monthlyPayment(int months) {
        if (months <= 0) {
            throw new IllegalArgumentException("months doit être supérieur à 0");
        }

        // monthly rate = annual rate / 12
        BigDecimal monthlyRate = annualRate.divide(BigDecimal.valueOf(12), MathContext.DECIMAL128);

        // rate of 0: simply divide the principal by the number of months
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            return principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
        }

        // f = (1 + r) to the power n
        BigDecimal f = BigDecimal.ONE.add(monthlyRate).pow(months, MathContext.DECIMAL128);

        // payment = principal * r * f / (f - 1)
        BigDecimal payment = principal.multiply(monthlyRate).multiply(f)
                .divide(f.subtract(BigDecimal.ONE), MathContext.DECIMAL128);

        return payment.setScale(2, RoundingMode.HALF_UP);
    }
}