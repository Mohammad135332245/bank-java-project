package banque.agent;

import banque.dao.AccountDao;
import banque.dao.Db;
import banque.dao.LoanDao;
import banque.dao.RequestDao;
import banque.dao.TransactionDao;
import banque.model.Account;
import banque.model.AccountRequest;
import banque.model.AccountStatus;
import banque.model.Loan;
import banque.model.LoanRequest;
import banque.model.Request;
import banque.model.SavingsAccount;
import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Automatic tasks that run on a timer (via ScheduledExecutorService in AgentManager),
// instead of waiting for a client to trigger them.
public class DailyJobs implements Runnable {

    private final AccountDao accountDao = new AccountDao();
    private final LoanDao loanDao = new LoanDao();
    private final TransactionDao transactionDao = new TransactionDao();

    private final RequestDao requestDao = new RequestDao();
    private final AgentManager agentManager;

    public DailyJobs(AgentManager agentManager) {
        this.agentManager = agentManager;
    }

    @Override
    public void run() {
        // Each job is protected: an exception escaping run() would stop the scheduler silently.
        safely("resetCounters", this::resetCounters);
        safely("applyInterest", this::applyInterest);
        safely("collectLoanPayments", this::collectLoanPayments);
        safely("recoverStuckRequests", this::recoverStuckRequests);
    }

    // Runs one job and prints its error, so the other jobs and the next runs still happen.
    private void safely(String name, Runnable job) {
        try {
            job.run();
        } catch (Exception e) {
            System.err.println(name + ": " + e);
        }
    }

    // Resets the withdrawal limits. In the demo, one pass of DailyJobs = one month,
    // so the daily limit of joint accounts is reset at the same time.
    private void resetCounters() {
        Connection c = null;
        try {
            c = Db.borrow();
            accountDao.resetWithdrawalCounters(c);
        } catch (SQLException e) {
            System.err.println("resetCounters: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            Db.giveBack(c);
        }
    }

    // Adds one month of interest to all active savings accounts and writes it in the history.
    private void applyInterest() {
        Connection c = null;
        try {
            c = Db.borrow();

            // Stream: keep the ids of the savings accounts that will receive interest.
            List<Long> ids = accountDao.findAll(c).stream()
                    .filter(a -> a instanceof SavingsAccount)
                    .map(Account::getId)
                    .sorted()
                    .toList();

            // Transaction: interest and history are saved together, or not at all.
            c.setAutoCommit(false);

            // Lock the accounts so no balance changes while we calculate.
            for (long id : ids) {
                accountDao.lockInOrder(c, id, id);
            }

            // Write one INTEREST line per account, with the same formula as the SQL query.
            for (long id : ids) {
                SavingsAccount account = (SavingsAccount) accountDao.findById(c, id);
                if (account.getStatus() != AccountStatus.ACTIVE || account.getBalance().signum() <= 0) {
                    continue;
                }
                BigDecimal interest = monthlyInterest(account.getBalance(), account.getInterestRate());
                if (interest.signum() > 0) {
                    transactionDao.save(c, new Transaction(TransactionType.INTEREST, 0, id,
                            interest, TransactionStatus.SUCCESS, null));
                }
            }

            // Add the money (one query for all the savings accounts).
            accountDao.addInterestToSavings(c);
            c.commit();
        } catch (SQLException e) {
            // Caught here so that one error does not stop the next scheduled runs.
            System.err.println("applyInterest: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            Db.giveBack(c); // rollback if there was no commit
        }
    }

    // Takes one monthly payment for every loan that is not paid off.
    private void collectLoanPayments() {
        Connection c = null;
        try {
            c = Db.borrow();
            for (Loan loan : loanDao.findActive(c)) {
                try {
                    collectOne(c, loan);
                } catch (SQLException | RuntimeException e) {
                    // Cancel this loan only, then continue with the next ones.
                    c.rollback();
                    c.setAutoCommit(true);
                    System.err.println("Loan " + loan.getId() + ": " + e);
                }
            }
        } catch (SQLException e) {
            System.err.println("collectLoanPayments: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            Db.giveBack(c);
        }
    }

    // One loan = one transaction: money, remaining amount and history go together.
    private void collectOne(Connection c, Loan loan) throws SQLException {
        c.setAutoCommit(false);

        // Interest of this month, on what is still owed.
        BigDecimal interest = monthlyInterest(loan.getRemaining(), loan.getAnnualRate());
        BigDecimal totalDue = loan.getRemaining().add(interest);

        // Never take more than what is still owed (last payment).
        BigDecimal payment = loan.monthlyPayment(loan.getMonths()).min(totalDue);

        long accountId = loan.getAccount().getId();

        // Safe withdrawal: false if the account is inactive or has not enough money.
        boolean paid = accountDao.withdrawAtomic(c, accountId, payment);
        if (paid) {
            loanDao.updateRemaining(c, loan.getId(), totalDue.subtract(payment));
        }

        transactionDao.save(c, new Transaction(TransactionType.LOAN_PAYMENT, accountId, 0, payment,
                paid ? TransactionStatus.SUCCESS : TransactionStatus.REFUSED,
                paid ? null : "Solde insuffisant ou compte inactif"));
        c.commit();
        c.setAutoCommit(true);
    }

    // balance x annual rate / 12, rounded to 2 decimals.
    private BigDecimal monthlyInterest(BigDecimal amount, BigDecimal annualRate) {
        return amount.multiply(annualRate)
                .divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
    }

    /**
     * Puts forgotten requests back in the agents' queues.
     *
     * The queues are in memory, so they are lost when the program stops,
     * but the requests stay PENDING in MySQL. This function reads them and
     * submits them again, so that an agent can handle them.
     *
     * Requests less than 1 minute old are skipped: they are just waiting their turn.
     * The status is not changed here: the agent does it with claim(), which also
     * prevents a request from being handled twice.
     */
    private void recoverStuckRequests() {
        Connection c = null;
        try {
            c = Db.borrow();

            // All PENDING requests, oldest first
            List<Request> pending = requestDao.findPending(c);
            LocalDateTime limit = LocalDateTime.now().minusMinutes(1);

            for (Request req : pending) {
                // Too recent: not stuck, skip it
                if (req.getCreatedAt().isAfter(limit)) continue;

                // Put the request in the right queue
                if (req instanceof AccountRequest ar) {
                    agentManager.submit(ar);
                } else if (req instanceof LoanRequest lr) {
                    agentManager.submit(lr);
                }
            }
        } catch (InterruptedException e) {
            // The bank is shutting down: restore the interrupt flag
            Thread.currentThread().interrupt();
        } catch (SQLException | RuntimeException e) {
            // Print the error, but let the daily jobs continue
            System.err.println("[DailyJobs] recoverStuckRequests failed: " + e.getMessage());
        } finally {
            Db.giveBack(c);
        }
    }
}