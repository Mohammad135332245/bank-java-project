package banque.model;

/** La sorte d'opération enregistrée dans l'historique. */
public enum TransactionType {
    DEPOSIT,        // dépôt
    WITHDRAWAL,     // retrait
    TRANSFER,       // virement
    BILL,           // paiement de facture
    INTEREST,       // versement des intérêts
    LOAN_PAYMENT    // mensualité d'un crédit
}