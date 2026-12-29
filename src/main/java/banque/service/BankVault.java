package banque.service;

import java.math.BigDecimal;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class BankVault {

    private BigDecimal cash;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition cashAvailable = lock.newCondition();

    public BankVault(BigDecimal cash) {
        this.cash = cash;
    }

    public BigDecimal getCash() {
        return cash;
    }

    public void setCash(BigDecimal cash) {
        this.cash = cash;
    }


    // Retire de l'argent du coffre ; si le coffre n'a pas assez, le thread ATTEND
    public void withdrawCash(BigDecimal amount) throws InterruptedException {

        // 1. Refuser un montant vide, nul ou négatif
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Montant invalide");
        }

        // 2. Entrer : un seul thread à la fois touche au coffre
        lock.lock();
        try {
            // 3. Tant qu'il n'y a pas assez d'argent : attendre dans la "salle d'attente"
            while (cash.compareTo(amount) < 0) {
                System.out.println("[" + Thread.currentThread().getName() + "] attend : coffre = "
                        + cash + ", besoin = " + amount);
                cashAvailable.await();   // rouvre la porte et dort jusqu'à un signalAll()
            }

            // 4. Il y a assez : retirer
            cash = cash.subtract(amount);
            System.out.println("[" + Thread.currentThread().getName() + "] retire " + amount
                    + " -> reste " + cash);
        } finally {
            // 5. Toujours ressortir et rouvrir la porte, même en cas d'erreur
            lock.unlock();
        }
    }

    // Ajoute de l'argent au coffre, puis RÉVEILLE les threads qui attendent
    public void depositCash(BigDecimal amount) {

        // 1. Refuser un montant vide, nul ou négatif
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Montant invalide");
        }

        // 2. Entrer : un seul thread à la fois touche au coffre
        lock.lock();
        try {
            // 3. Ajouter l'argent
            cash = cash.add(amount);
            System.out.println("[" + Thread.currentThread().getName() + "] depose " + amount
                    + " -> coffre = " + cash);

            // 4. Prévenir TOUS les threads en attente : "il y a du nouveau, revérifiez !"
            cashAvailable.signalAll();
        } finally {
            // 5. Rouvrir la porte : les threads réveillés pourront alors reprendre le verrou
            lock.unlock();
        }
    }
}