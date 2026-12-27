package banque.model;

import java.time.LocalDateTime;

// Base class for all requests sent by clients (account creation or loans).
// It's abstract because a request is always a specific type, never just a generic "Request".
public abstract class Request {
    // final because once a request is created, its ID, client, and creation time never change.
    protected final long id;
    protected final Client client;
    // Not final because an agent updates the status and writes their name here when handling it.
    protected RequestStatus status;
    protected String handledBy;
    protected LocalDateTime createdAt;

    public Request(long id, Client client) {
        this.id = id;
        this.client = client;
        // Every new request starts as PENDING until an agent takes it.
        this.status = RequestStatus.PENDING;
        this.handledBy = null;
        this.createdAt = LocalDateTime.now();
    }

    // Only status and handledBy have setters because the other fields are final.
    public long getId() { return id; }

    public Client getClient() { return client; }

    public RequestStatus getStatus() { return status; }

    public void setStatus(RequestStatus status) { this.status = status; }

    public String getHandledBy() { return handledBy; }

    public void setHandledBy(String handledBy) { this.handledBy = handledBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}