package banque.agent;

// Automatic tasks that run on a timer (via ScheduledExecutorService in AgentManager),
// instead of waiting for a client to trigger them.
public class DailyJobs implements Runnable {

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

    // Finds requests stuck in VALIDATED/PENDING for too long and puts them back in the queue.
    private void recoverStuckRequests() {
        // TODO: Query RequestDao for stuck requests and re-queue them.
    }
}