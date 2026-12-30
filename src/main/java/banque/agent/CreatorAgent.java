package banque.agent;

import banque.dao.AccountDao;
import banque.dao.Db;
import banque.dao.RequestDao;
import banque.dao.TransactionDao;
import banque.model.Account;
import banque.model.AccountRequest;
import banque.model.RequestStatus;
import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.BlockingQueue;

// Worker thread that takes account creation requests from the queue and opens the accounts.
// Extends BankAgent so it reuses the name and BlockingQueue setup.
public class CreatorAgent extends BankAgent<AccountRequest> {

    // DAOs = the classes that talk to the database (one per table)
    private final RequestDao requestDao = new RequestDao();
    private final AccountDao accountDao = new AccountDao();
    private final TransactionDao transactionDao = new TransactionDao();

    public CreatorAgent(String name, BlockingQueue<AccountRequest> queue) {
        super(name, queue);
    }

    @Override
    public void run() {
        // run() returns nothing: the client already got his OpResult from requestAccount().
        // The agent works in the background and writes its result in the database.

        // The history table stores the thread name: use the agent's name (creator-1...)
        Thread.currentThread().setName(name);

        // Work until the bank shuts down (shutdown = the thread gets interrupted)
        while (!Thread.currentThread().isInterrupted()) {
            try {
                // take() removes the next request; it sleeps while the queue is empty
                process(queue.take());
            } catch (InterruptedException e) {
                // Interrupted while waiting: restore the flag and leave the loop
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    // Handles ONE request from start to finish
    private void process(AccountRequest request) throws InterruptedException {
        Connection c = null; // declared outside try so finally can give it back
        try {
            // Take a free connection from the pool (waits if all are busy)
            c = Db.borrow();
            // Start a transaction: nothing is saved until commit
            c.setAutoCommit(false);

           // 1. Claim the request (PENDING -> VALIDATED). False = someone already took it.
           // The UPDATE locks the row until commit, so a second agent has to wait,
           // then finds it is no longer PENDING. Only one agent creates the account.
            if (!requestDao.claim(c, request.getId(), name)) {
                return;
            }

            // 2. Mark it DONE before creating: create() commits everything together,
            // because the function done doesn t have commit in it but create does that why we switched the  steps
            // so we get account + DONE, or nothing (the request stays PENDING).
            requestDao.updateStatus(c, request.getId(), RequestStatus.DONE);
            Account account = accountDao.create(c, request.getType(),
                    request.getInitialDeposit(), request.getClient().getId());

            // 3. Update the Java object too (the database is already up to date)
            request.setHandledBy(name);
            request.setStatus(RequestStatus.DONE);
            System.out.println("[" + name + "] account " + account.getNumber()
                    + " created (request " + request.getId() + ")");

            // 4. Record the initial deposit in the history (table "operation").
            //    TransactionDao saves it in the database; OpResult would not,
            //    it is only an answer returned to a caller.
            //    0 = no source account, because it is a deposit.
            if (request.getInitialDeposit().signum() > 0) {
                transactionDao.save(c, new Transaction(TransactionType.DEPOSIT, 0, account.getId(),
                        request.getInitialDeposit(), TransactionStatus.SUCCESS, "Dépôt initial"));
                c.commit();
            }
        } catch (SQLException | RuntimeException e) {
            // One bad request must not kill the agent
            System.err.println("[" + name + "] request " + request.getId() + " failed: " + e.getMessage());
        } finally {
            Db.giveBack(c); // rolls back anything not committed
        }
    }
}