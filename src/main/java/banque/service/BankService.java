package banque.service;

import banque.dao.AccountDao;
import banque.dao.Db;
import banque.dao.TransactionDao;
import banque.model.OpResult;
import banque.model.Session;
import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;

public class BankService {

    // Les outils pour parler à la base : les comptes et l'historique
    private final AccountDao accountDao = new AccountDao();
    private final TransactionDao transactionDao = new TransactionDao();

    // s = le client connecté, accountId = son compte, amount = la somme à déposer
    public OpResult deposit(Session s, long accountId, BigDecimal amount) {

        // 1. Refuser un montant vide, nul ou négatif (signum donne le signe)
        if (amount == null || amount.signum() <= 0) {
            return result(false, "Montant invalide", null);
        }

        Connection c = null; // déclarée ici pour pouvoir la rendre dans finally
        try {
            // 2. Prendre une connexion libre (on attend s'il n'y en a pas)
            c = Db.borrow();

            // 3. Stream : un des comptes du client a-t-il ce numéro ?
            boolean owner = accountDao.findByOwner(c, s.client().getId()).stream()
                    .anyMatch(a -> a.getId() == accountId);
            if (!owner) {
                return result(false, "Ce compte n'est pas le vôtre", null);
            }

            // 4. Ne rien valider automatiquement : c'est tout ou rien
            c.setAutoCommit(false);

            // 5. Ajouter l'argent ; done = false si le compte n'est pas actif
            boolean done = accountDao.deposit(c, accountId, amount);
            String reason = done ? null : "Compte inactif"; // ? : est un if court
            TransactionStatus status = done ? TransactionStatus.SUCCESS : TransactionStatus.REFUSED;

            // 6. Noter l'opération (0 = pas de compte source pour un dépôt)
            transactionDao.save(c, new Transaction(
                    TransactionType.DEPOSIT, 0, accountId, amount, status, reason));

            // 7. Lire le nouveau solde, puis valider argent + historique ensemble
            BigDecimal balance = accountDao.findById(c, accountId).getBalance();
            c.commit();

            // 8. Répondre au client
            return result(done, reason, balance);

        } catch (SQLException e) {
            // Erreur de la base de données : on répond par un refus au lieu de planter.
            // Rien n'a été validé (pas de commit) : giveBack annule tout avec un rollback.
            return result(false, "Erreur base de données : " + e.getMessage(), null);
        } catch (InterruptedException e) {
            // Le thread a été interrompu pendant qu'il attendait une connexion
            Thread.currentThread().interrupt();
            return result(false, "Opération interrompue", null);
        } finally {
            // 9. Toujours rendre la connexion ; si pas de commit, tout est annulé

            Db.giveBack(c);
        }
    }

    // Petite fonction pour créer la réponse avec le nom du thread
    private OpResult result(boolean success, String reason, BigDecimal balance) {
        return new OpResult(success, reason, Thread.currentThread().getName(), balance);
    }
}