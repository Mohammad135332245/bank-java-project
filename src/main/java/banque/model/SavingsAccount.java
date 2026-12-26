package banque.model;

import java.math.BigDecimal;

public class SavingsAccount extends Account {

    private BigDecimal interestRate;
    private int maxWithdrawalsPerMonth;
    private int withdrawalsThisMonth;

    public SavingsAccount(long id, String number, BigDecimal balance, AccountStatus status,
            BigDecimal interestRate, int maxWithdrawalsPerMonth) {
        super(id, number, balance, status);
        this.interestRate = interestRate;
        this.maxWithdrawalsPerMonth = maxWithdrawalsPerMonth;
        this.withdrawalsThisMonth = 0;
    }

    public BigDecimal getInterestRate() {
        return interestRate;
    }

    public void setInterestRate(BigDecimal interestRate) {
        this.interestRate = interestRate;
    }

    public int getMaxWithdrawalsPerMonth() {
        return maxWithdrawalsPerMonth;
    }

    public void setMaxWithdrawalsPerMonth(int maxWithdrawalsPerMonth) {
        this.maxWithdrawalsPerMonth = maxWithdrawalsPerMonth;
    }

    public int getWithdrawalsThisMonth() {
        return withdrawalsThisMonth;
    }

    public void setWithdrawalsThisMonth(int withdrawalsThisMonth) {
        this.withdrawalsThisMonth = withdrawalsThisMonth;
    }
    @Override
    public boolean canWithdraw(BigDecimal amount) {
        if (getStatus() != AccountStatus.ACTIVE || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return getBalance().compareTo(amount) >= 0 && getWithdrawalsThisMonth() <getMaxWithdrawalsPerMonth() ;
    }
}
