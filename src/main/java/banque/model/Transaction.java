package banque.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Une ligne de l'historique : une opération, réussie ou refusée. */
public class Transaction {

    private long id;
    private TransactionType type;
    private long fromAccountId;
    private long toAccountId;
    private BigDecimal amount;
    private TransactionStatus status;
    private String reason;
    private String threadName;
    private LocalDateTime createdAt;

    // ===== Constructeur 1 : une nouvelle opération, pas encore dans la base =====
    public Transaction(TransactionType type, long fromAccountId, long toAccountId,
                       BigDecimal amount, TransactionStatus status, String reason) {
        this.type = type;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
        this.status = status;
        this.reason = reason;
        this.threadName = Thread.currentThread().getName(); // le thread qui fait l'opération
        this.createdAt = LocalDateTime.now();                // la date et l'heure actuelles
    }

    // ===== Constructeur 2 : une opération relue depuis la base =====
    public Transaction(long id, TransactionType type, long fromAccountId, long toAccountId,
                       BigDecimal amount, TransactionStatus status, String reason,
                       String threadName, LocalDateTime createdAt) {
        this.id = id;
        this.type = type;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
        this.status = status;
        this.reason = reason;
        this.threadName = threadName;
        this.createdAt = createdAt;
    }

    // ===== Getters et setters =====
    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public TransactionType getType() {
        return type;
    }

    public void setType(TransactionType type) {
        this.type = type;
    }

    public long getFromAccountId() {
        return fromAccountId;
    }

    public void setFromAccountId(long fromAccountId) {
        this.fromAccountId = fromAccountId;
    }

    public long getToAccountId() {
        return toAccountId;
    }

    public void setToAccountId(long toAccountId) {
        this.toAccountId = toAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public void setStatus(TransactionStatus status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getThreadName() {
        return threadName;
    }

    public void setThreadName(String threadName) {
        this.threadName = threadName;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}