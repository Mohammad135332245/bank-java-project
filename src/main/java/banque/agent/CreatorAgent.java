package banque.agent;

import banque.model.AccountRequest;
import banque.model.RequestStatus;

import java.util.concurrent.BlockingQueue;

// Worker thread that takes account creation requests from the queue and opens the accounts.
// Extends BankAgent so it reuses the name and BlockingQueue setup.
public class CreatorAgent extends BankAgent<AccountRequest> {

    public CreatorAgent(String name, BlockingQueue<AccountRequest> queue) {
        super(name, queue);
    }

    @Override
    public void run() {
        // Keep looping as long as the thread pool hasn't told this agent to stop.
        while (!Thread.currentThread().isInterrupted()) {
            try {
                // If the queue is empty, take() puts this thread to sleep (using almost no CPU).
                // As soon as a new AccountRequest is added, it wakes up and grabs it.
                AccountRequest request = queue.take();

                // Record which agent thread picked up this request.
                request.setHandledBy(name);
                request.setStatus(RequestStatus.VALIDATED);

                // TODO: Call AccountDao / BankService here to actually create the account in MySQL.

                // Once the account is created, mark the request as finished.
                request.setStatus(RequestStatus.DONE);
            } catch (InterruptedException e) {
                // If the manager shuts down the pool while we're sleeping in take(),
                // restore the interrupt flag and exit the loop cleanly.
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}