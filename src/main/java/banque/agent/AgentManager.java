package banque.agent;

import banque.model.AccountRequest;
import banque.model.LoanRequest;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;

// Manages all the thread pools and queues that keep the bank's agents running.
public class AgentManager {
    // AgentManager doesn't need any setters.
    // The constructor already gives all five variables their values,
    // and they shouldn't change after that, that's why final was used.
    private final ExecutorService creatorPool;
    private final ExecutorService loanPool;
    // The scheduler is an alarm clock for your bank: it runs a piece of code at set times,
    // without anyone asking.
    private final ScheduledExecutorService scheduler;
    // BlockingQueue stores the requests, and if there are none, the agent thread sleeps while it waits.
    // It doesn't stop waiting: as soon as a request is added, the queue wakes the agent up, and the agent takes it.
    // When empty, the agent calls take() and sleeps (using almost no CPU).
    private final BlockingQueue<AccountRequest> accountQueue;
    private final BlockingQueue<LoanRequest> loanQueue;

    public AgentManager() {
        // Limits account creation to 3 threads and reuses them.
        this.creatorPool = Executors.newFixedThreadPool(3);
        // Keeps loans on their own 2 threads, so they don't block account creation.
        this.loanPool = Executors.newFixedThreadPool(2);
        // The scheduler is an alarm clock for your bank: it runs a piece of code at set times,
        // without anyone asking.
        this.scheduler = Executors.newScheduledThreadPool(1);
        // Holds requests safely until a creator agent takes one.
        this.accountQueue = new LinkedBlockingQueue<>();
        // Same, for loan agents.
        this.loanQueue = new LinkedBlockingQueue<>();
    }

    // Getters only — setters aren't used because the values are final.
    public ExecutorService getCreatorPool() { return creatorPool; }

    public ExecutorService getLoanPool() { return loanPool; }

    public ScheduledExecutorService getScheduler() { return scheduler; }

    public BlockingQueue<AccountRequest> getAccountQueue() { return accountQueue; }

    public BlockingQueue<LoanRequest> getLoanQueue() { return loanQueue; }

    // Lance les agents : 3 pour les comptes, 2 pour les prêts
    public void start() {
        for (int i = 1; i <= 3; i++) {
            creatorPool.execute(new CreatorAgent("creator-" + i, accountQueue));
        }
        for (int i = 1; i <= 2; i++) {
            loanPool.execute(new LoanAgent("loan-" + i, loanQueue));
        }
    }

    // Stops all pools cleanly when the program finishes.
    public void shutdown() {
        creatorPool.shutdown();
        loanPool.shutdown();
        scheduler.shutdown();
    }
}