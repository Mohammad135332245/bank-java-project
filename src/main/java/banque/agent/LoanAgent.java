package banque.agent;

import banque.model.LoanRequest;
import banque.model.RequestStatus;

import java.util.concurrent.BlockingQueue;

// Worker thread that handles loan requests: decides whether to approve or refuse them.
// Runs on its own thread pool (loanPool) so lots of loan requests don't slow down account creation.
public class LoanAgent extends BankAgent<LoanRequest> {

    public LoanAgent(String name, BlockingQueue<LoanRequest> queue) {
        super(name, queue);
    }

    @Override
    public void run() {
        // Keep waiting for loan requests until the bank shuts down.
        while (!Thread.currentThread().isInterrupted()) {
            try {
                // Sleeps while the queue is empty and wakes up when a LoanRequest arrives.
                LoanRequest request = queue.take();

                // Mark who is handling this request.
                request.setHandledBy(name);

                // TODO: Check the client's balance/eligibility and either approve (create a Loan) or refuse.
                // Placeholder decision for now:
                request.setStatus(RequestStatus.VALIDATED);
                request.setStatus(RequestStatus.DONE);
            } catch (InterruptedException e) {
                // Stop cleanly when AgentManager calls shutdownNow().
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}