package banque.service;

import banque.agent.AgentManager;
import banque.dao.AccountDao;
import banque.dao.Db;
import banque.dao.RequestDao;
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
import banque.agent.AgentManager;
import banque.dao.RequestDao;
import banque.model.AccountRequest;
import banque.model.AccountType;
import banque.model.CurrentAccount;
import banque.model.LoanRequest;

public class BankService {

    private final RequestDao requestDao = new RequestDao();
    private final AgentManager agentManager;

    public BankService(AgentManager agentManager) {
        this.agentManager = agentManager;
    }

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

    // Petite fonction pour créer la réponse avec le nom du thread
    private OpResult result(boolean success, String reason, BigDecimal balance) {
        return new OpResult(success, reason, Thread.currentThread().getName(), balance);
    }

    // Demande d'ouverture de compte : on l'enregistre, un agent la traitera plus tard
    public OpResult requestAccount(Session s, AccountType type, BigDecimal initialDeposit) {
        // 1. Refuser une demande incomplète
        if (type == null) {
            return result(false, "Type de compte manquant", null);
        }
        if (initialDeposit == null || initialDeposit.signum() < 0) {
            return result(false, "Dépôt initial invalide", null);
        }

        Connection c = null;
        try {
            c = Db.borrow();
            // 3. Enregistrer la demande (id = 0 : c'est MySQL qui donne le vrai id)
            long id = requestDao.save(c, new AccountRequest(0, s.client(), type, initialDeposit));
            // 4. Mettre la demande avec son vrai id dans la file : un agent se réveille
            agentManager.getAccountQueue().add(new AccountRequest(id, s.client(), type, initialDeposit));
            return result(true, "Demande de compte envoyée (n° " + id + ")", null);

        } catch (SQLException e) {
            return result(false, "Erreur base de données : " + e.getMessage(), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return result(false, "Opération interrompue", null);
        } finally {
            Db.giveBack(c);
        }
    }

    public OpResult requestLoan(Session s, long accountId, BigDecimal amount, int months) {

        if (amount == null || amount.signum() <= 0) {
            return result(false, "Montant invalide", null);
        }
        if (months <= 0) {
            return result(false, "Durée invalide", null);
        }

        Connection c = null;
        try {
            c = Db.borrow();

            boolean owner = accountDao.findByOwner(c, s.client().getId()).stream()
                    .anyMatch(a -> a.getId() == accountId);
            if (!owner) {
                return result(false, "Ce compte n'est pas le vôtre", null);
            }

            // 4. Le crédit est versé sur un compte courant actif
            Account account = accountDao.findById(c, accountId);
            if (!(account instanceof CurrentAccount current)) {
                return result(false, "Il faut un compte courant", null);
            }
            if (current.getStatus() != AccountStatus.ACTIVE) {
                return result(false, "Compte inactif", null);
            }
            // 5. Enregistrer la demande, puis la mettre dans la file avec son vrai id
            long id = requestDao.save(c, new LoanRequest(0, s.client(), current, amount, months));
            agentManager.getLoanQueue().add(new LoanRequest(id, s.client(), current, amount, months));
            // 6. Répondre au client sans attendre l'agent
            return result(true, "Demande de crédit envoyée (n° " + id + ")", null);
        } catch (SQLException e) {
            return result(false, "Erreur base de données : " + e.getMessage(), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return result(false, "Opération interrompue", null);
        } finally {
            Db.giveBack(c);
        }
    }


}