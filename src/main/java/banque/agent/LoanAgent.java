package banque.agent;

// Les DAO : les classes qui parlent à la base de données
import banque.dao.AccountDao;
import banque.dao.Db;
import banque.dao.LoanDao;
import banque.dao.RequestDao;
import banque.dao.TransactionDao;
// Les objets manipulés
import banque.model.Loan;
import banque.model.LoanRequest;
import banque.model.RequestStatus;
import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.BlockingQueue;

// Agent des prêts : il traite les demandes de la file, sur son propre thread
public class LoanAgent extends BankAgent<LoanRequest> {

    // Nos règles : taux de 6 % par an, mensualité de 40 % du salaire au maximum
    private static final BigDecimal ANNUAL_RATE = new BigDecimal("0.06");
    private static final BigDecimal MAX_PART = new BigDecimal("0.40");

    // Un outil par table de la base
    private final RequestDao requestDao = new RequestDao();
    private final LoanDao loanDao = new LoanDao();
    private final AccountDao accountDao = new AccountDao();
    private final TransactionDao transactionDao = new TransactionDao();

    // Le constructeur donne le nom et la file à la classe mère BankAgent
    public LoanAgent(String name, BlockingQueue<LoanRequest> queue) {
        super(name, queue);
    }

    // La vie de l'agent : attendre une demande, la traiter, recommencer
    @Override
    public void run() {
        Thread.currentThread().setName(name); // ce nom est noté dans l'historique

        // Continuer tant que personne ne demande l'arrêt
        while (!Thread.currentThread().isInterrupted()) {
            try {
                process(queue.take()); // take : dort tant que la file est vide
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // remettre le signal d'arrêt
                break;                              // sortir de la boucle
            }
        }
    }

    // Traite UNE seule demande
    private void process(LoanRequest request) throws InterruptedException {
        Connection c = null; // déclarée ici pour la rendre dans finally
        try {
            c = Db.borrow();        // emprunter une connexion
            c.setAutoCommit(false); // ne rien valider avant la fin : tout ou rien

            // 1. Réserver la demande : un seul agent peut la prendre
            if (!requestDao.claim(c, request.getId(), name)) {
                return; // déjà prise par un autre
            }

            // 2. Préparer le prêt (id 0 : pas encore enregistré) et calculer la mensualité
            Loan loan = new Loan(0, request.getClient(), request.getAccount(),
                    request.getAmount(), ANNUAL_RATE);
            BigDecimal payment = loan.monthlyPayment(request.getMonths());

            // 3. Vérifier le salaire : compareTo <= 0 veut dire "inférieur ou égal"
            BigDecimal limit = request.getClient().getMonthlySalary().multiply(MAX_PART);
            boolean accepted = payment.compareTo(limit) <= 0;

            // 4. Verser l'argent ; deposit répond false si le compte n'est pas actif
            if (accepted) {
                accepted = accountDao.deposit(c, request.getAccount().getId(), request.getAmount());
            }

            // 5. Garder une trace : le prêt et l'opération
            if (accepted) {
                long loanId = loanDao.save(c, loan);
                transactionDao.save(c, new Transaction(TransactionType.DEPOSIT, 0,
                        request.getAccount().getId(), request.getAmount(),
                        TransactionStatus.SUCCESS, "Versement du prêt " + loanId));
            }

            // 6. Terminer la demande (DONE ou REFUSED), puis tout valider
            RequestStatus status = accepted ? RequestStatus.DONE : RequestStatus.REFUSED;
            requestDao.updateStatus(c, request.getId(), status);
            c.commit();

            // 7. Mettre à jour l'objet Java et afficher le résultat
            request.setHandledBy(name);
            request.setStatus(status);
            System.out.println("[" + name + "] demande " + request.getId() + " : " + status);

        } catch (SQLException | RuntimeException e) {
            // Une demande en erreur ne doit pas arrêter l'agent
            System.err.println("[" + name + "] demande " + request.getId() + " échouée : " + e.getMessage());
        } finally {
            // Toujours rendre la connexion ; ce qui n'est pas validé est annulé
            Db.giveBack(c);
        }
    }
}