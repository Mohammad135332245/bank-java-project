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

import java.sql.SQLException;
import banque.model.AccountRequest;
import banque.model.AccountType;
import banque.model.CurrentAccount;
import banque.model.LoanRequest;
import java.util.Comparator;
import java.util.List;

import java.util.Comparator;
import java.util.List;

public class BankService {

    private final RequestDao requestDao = new RequestDao();
    private final AgentManager agentManager;

    public BankService(AgentManager agentManager) {
        this.agentManager = agentManager;
    }

    // Les outils pour parler à la base : les comptes et l'historique
    private final AccountDao accountDao = new AccountDao();
    private final TransactionDao transactionDao = new TransactionDao();
    private final AccountLocks accountLocks = new AccountLocks();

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




    
   public OpResult transfer(Session s, long fromId, long toId, BigDecimal amount) {
    // 1. Validate inputs early so we don't waste a database connection
    if (fromId == toId) {
        return result(false, "Cannot transfer to the same account", null);
    }
    if (amount == null || amount.signum() <= 0) {
        return result(false, "Montant invalide", null);
    }

    // Declared outside try so we can safely unlock and return the connection in finally
    Connection c = null;
    Account from = null;
    Account to = null;
    boolean locked = false;

    try {
        // 2. Take a free database connection from the pool (waits if all are busy)
        c = Db.borrow();

        // 3. Security check: make sure the logged-in client actually owns the source account from session
        boolean owner = accountDao.findByOwner(c, s.client().getId()).stream()
                .anyMatch(a -> a.getId() == fromId);
        if (!owner) {
            return result(false, "Ce compte n'est pas le vôtre", null);
        }

        // 4. Load both Account objects (needed for lockBoth and refusalReason)
        from = accountDao.findById(c, fromId);
        to = accountDao.findById(c, toId);
        if (from == null || to == null) {
            return result(false, "Compte introuvable", null);
        }

        // 5. Lock both accounts in Java memory so no other thread touches them at the same time
        //    (lockBoth always locks the smaller ID first to prevent deadlocks, with a 2s timeout)
        locked = accountLocks.lockBoth(from, to);
        if (!locked) {
            return result(false, "Compte occupé, veuillez réessayer", null);
        }

        // 6. Start an "all or nothing" SQL transaction (nothing is saved until commit())
        c.setAutoCommit(false);

        //    Lock both rows in the database too (in ascending ID order) for multi-process safety
        accountDao.lockInOrder(c, fromId, toId);

        //    Re-read the source account now that it's locked, so we have the freshest balance
        //     because a modification could happen 
        from = accountDao.findById(c, fromId);

        boolean done;
        String reason = null;
        TransactionStatus status;

        // 7. Check rules in Java first (to give a clear reason), then execute withdraw + deposit
        // each account have specific rules to follow
        if (!from.canWithdraw(amount)) {
            done = false;
            reason = refusalReason(from, amount);
        // withdraw from the account that send the money and check 
        } else if (!accountDao.withdrawAtomic(c, fromId, amount)) {
            done = false;
            reason = "Refusé : le solde a changé pendant l'opération";
        //deposit in account  where he want and check 
        } else if (!accountDao.deposit(c, toId, amount)) {
            // If destination is inactive/missing, undo the withdrawal we just did
            done = false;
            reason = "Compte destination inactif";
            c.rollback();
        } else {
            done = true;
        }

        status = done ? TransactionStatus.SUCCESS : TransactionStatus.REFUSED;

        // 8. Save the transfer attempt (whether SUCCESS or REFUSED) to the history table
        transactionDao.save(c, new Transaction(
                TransactionType.TRANSFER, fromId, toId, amount, status, reason));

        // 9. Read the updated source balance and permanently save everything together
        BigDecimal balance = accountDao.findById(c, fromId).getBalance();
        c.commit();

        return result(done, reason, balance);

    } catch (SQLException e) {
        // Any SQL error returns a clean refusal (Db.giveBack will roll back uncommitted changes)
        return result(false, "Erreur base de données : " + e.getMessage(), null);
    } catch (InterruptedException e) {
        // Restore the thread's interrupt flag if it was interrupted while waiting
        Thread.currentThread().interrupt();
        return result(false, "Opération interrompue", null);
    } finally {
        // 10. Always clean up: unlock only if we locked, and always return the connection
        if (locked) {
            accountLocks.unlockBoth(from, to);
        }
        Db.giveBack(c);
    }
}
}

