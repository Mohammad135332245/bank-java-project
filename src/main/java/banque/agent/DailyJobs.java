package banque.agent;

import banque.dao.Db;
import banque.dao.RequestDao;
import banque.model.AccountRequest;
import banque.model.LoanRequest;
import banque.model.Request;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Automatic tasks that run on a timer (via ScheduledExecutorService in AgentManager),
// instead of waiting for a client to trigger them.
public class DailyJobs implements Runnable {

    private final RequestDao requestDao = new RequestDao();
    private final AgentManager agentManager;

    public DailyJobs(AgentManager agentManager) {
        this.agentManager = agentManager;
    }

    @Override
    public void run() {
        // Each time the scheduler "alarm clock" rings, run these three maintenance jobs in order.
        applyInterest();
        collectLoanPayments();
        recoverStuckRequests();
    }

    // Adds interest to savings accounts (e.g., once every 30 seconds in demo mode).
    private void applyInterest() {
        // TODO: Use AccountDao to add interest to all SavingsAccount rows.
    }

    // Subtracts the monthly payment from clients' accounts and lowers Loan.remaining.
    private void collectLoanPayments() {
        // TODO: Use Loan / AccountDao to collect scheduled repayments.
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