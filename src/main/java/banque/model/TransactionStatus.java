package banque.model;

/** Le résultat d'une opération. */
public enum TransactionStatus {
    SUCCESS,   // réussie
    REFUSED    // refusée (solde insuffisant, compte bloqué...)
}