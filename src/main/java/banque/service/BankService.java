package banque.service;

import banque.dao.AccountDao;
import banque.dao.Db;
import banque.dao.TransactionDao;
import banque.model.OpResult;
import banque.model.Session;
import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;
import banque.model.Account;
import banque.model.AccountStatus;
import banque.model.JointAccount;
import banque.model.SavingsAccount;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;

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

    // Retrait : la console et les bots appellent cette fonction
    public OpResult withdraw(Session s, long accountId, BigDecimal amount) {
        return withdrawOperation(s, accountId, amount, TransactionType.WITHDRAWAL, null);
    }

    // Paiement de facture : un retrait avec le nom du facturier
    public OpResult payBill(Session s, long accountId, String biller, BigDecimal amount) {
        if (biller == null || biller.isBlank()) {
            return result(false, "Facturier manquant", null);
        }
        return withdrawOperation(s, accountId, amount, TransactionType.BILL, "Facture : " + biller);
    }

    // Le vrai travail, partagé avec payBill (seul le type change : WITHDRAWAL ou BILL)
    private OpResult withdrawOperation(Session s, long accountId, BigDecimal amount, TransactionType type, String note) {

        // 1. Refuser un montant vide, nul ou négatif
        if (amount == null || amount.signum() <= 0) {
            return result(false, "Montant invalide", null);
        }

        Connection c = null;
        try {
            // 2. Prendre une connexion libre
            c = Db.borrow();

            // 3. Le compte appartient-il au client connecté ?
            boolean owner = accountDao.findByOwner(c, s.client().getId()).stream()
                    .anyMatch(a -> a.getId() == accountId);
            if (!owner) {
                return result(false, "Ce compte n'est pas le vôtre", null);
            }

            // 4. Tout ou rien : retrait + historique ensemble
            c.setAutoCommit(false);

            // 5. Vérifier la règle en Java (raison précise), puis retirer dans la base (sûr entre threads)
            Account account = accountDao.findById(c, accountId);
            boolean done;
            String reason = note;
            if (!account.canWithdraw(amount)) {
                done = false;
                reason = refusalReason(account, amount);
            } else {
                done = accountDao.withdrawAtomic(c, accountId, amount);
                if (!done) {
                    reason = "Refusé : le solde a changé pendant l'opération";
                }
            }
            TransactionStatus status = done ? TransactionStatus.SUCCESS : TransactionStatus.REFUSED;

            // 6. Noter l'opération (l'argent sort de accountId, 0 = aucun compte de destination)
            transactionDao.save(c, new Transaction(type, accountId, 0, amount, status, reason));

            // 7. Lire le nouveau solde, puis valider
            BigDecimal balance = accountDao.findById(c, accountId).getBalance();
            c.commit();

            // 8. Répondre au client
            return result(done, reason, balance);

        } catch (SQLException e) {
            return result(false, "Erreur base de données : " + e.getMessage(), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return result(false, "Opération interrompue", null);
        } finally {
            // 9. Toujours rendre la connexion (rollback automatique si pas de commit)
            Db.giveBack(c);
        }
    }

    // Trouve pourquoi canWithdraw a refusé, pour l'expliquer au client
    private String refusalReason(Account a, BigDecimal amount) {
        if (a.getStatus() != AccountStatus.ACTIVE) {
            return "Compte inactif";
        }
        if (a instanceof SavingsAccount sa
                && sa.getWithdrawalsThisMonth() >= sa.getMaxWithdrawalsPerMonth()) {
            return "Limite de retraits du mois atteinte";
        }
        if (a instanceof JointAccount ja
                && ja.getWithdrawnToday().add(amount).compareTo(ja.getDailyLimit()) > 0) {
            return "Plafond journalier dépassé";
        }
        return "Solde insuffisant";
    }
    // Les comptes du client connecté
    public List<Account> myAccounts(Session s) {
        Connection c = null;
        try {
            c = Db.borrow();
            return accountDao.findByOwner(c, s.client().getId());
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire les comptes", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } finally {
            Db.giveBack(c);
        }
    }

    // L'historique d'un compte du client, du plus récent au plus ancien
    public List<Transaction> history(Session s, long accountId) {
        Connection c = null;
        try {
            c = Db.borrow();

            // Stream : le compte appartient-il au client ?
            boolean owner = accountDao.findByOwner(c, s.client().getId()).stream()
                    .anyMatch(a -> a.getId() == accountId);
            if (!owner) {
                throw new SecurityException("Ce compte n'est pas le vôtre");
            }

            // Stream : trier par date, la plus récente en premier
            return transactionDao.findByAccount(c, accountId).stream()
                    .sorted(Comparator.comparing(Transaction::getCreatedAt).reversed())
                    .toList();
        } catch (SQLException e) {
            throw new RuntimeException("Impossible de lire l'historique", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } finally {
            Db.giveBack(c);
        }
    }
    // Petite fonction pour créer la réponse avec le nom du thread
    private OpResult result(boolean success, String reason, BigDecimal balance) {
        return new OpResult(success, reason, Thread.currentThread().getName(), balance);
    }
}