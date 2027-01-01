package banque.agent;

import banque.model.AccountRequest;
import banque.model.LoanRequest;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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

    // ===================== Membre 4 =====================

    // Dépose une demande d'ouverture de compte dans la file des CreatorAgent
    public void submit(AccountRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Demande vide");
        }
        accountQueue.add(request);
    }

    // Dépose une demande de prêt dans la file des LoanAgent
    public void submit(LoanRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Demande vide");
        }
        loanQueue.add(request);
    }

    // Programme DailyJobs toutes les 30 secondes (1 "mois" en mode démo)
    public void scheduleDailyJobs() {
        scheduleDailyJobs(30, TimeUnit.SECONDS);
    }

    // Même chose, avec une période choisie (utile pour les tests)
    public void scheduleDailyJobs(long period, TimeUnit unit) {
        DailyJobs jobs = new DailyJobs(this);              // this = cet AgentManager
        scheduler.scheduleAtFixedRate(() -> {
            System.out.println("[" + Thread.currentThread().getName() + "] DailyJobs : debut");
            try {
                jobs.run();
            } catch (Throwable t) {                          // Throwable : attrape aussi les Error
                // Si une erreur s'échappait de run(), le scheduler arrêterait DailyJobs pour toujours
                System.err.println("[DailyJobs] Erreur : " + t);
            }
        }, period, period, unit);
    }


    // Arrête proprement le réveil et tous les agents, puis attend qu'ils aient fini
    public void shutdown() {
        // 1. Le réveil d'abord : plus aucun DailyJobs ne sera lancé
        scheduler.shutdownNow();

        // 2. Interrompre les agents : ils dorment dans take() et ne s'arrêteraient jamais seuls
        creatorPool.shutdownNow();
        loanPool.shutdownNow();

        // 3. Attendre qu'ils aient vraiment terminé (au maximum 5 secondes par pool)
        try {
            boolean fini = scheduler.awaitTermination(5, TimeUnit.SECONDS);
            fini = creatorPool.awaitTermination(5, TimeUnit.SECONDS) && fini;
            fini = loanPool.awaitTermination(5, TimeUnit.SECONDS) && fini;

            if (fini) {
                System.out.println("[AgentManager] Tous les agents sont arretes");
            } else {
                System.err.println("[AgentManager] Certains threads ne se sont pas arretes a temps");
            }
        } catch (InterruptedException e) {
            // Le thread qui arrête la banque a lui-même été interrompu
            Thread.currentThread().interrupt();
        }
    }
}
