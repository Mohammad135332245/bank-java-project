package banque.model;

// Shows what stage a client request is currently in.
public enum RequestStatus {
    // Waiting in the queue, no agent has picked it up yet.
    PENDING,
    // Agent checked it and approved it.
    VALIDATED,
    // Agent checked it and said no.
    REFUSED,
    // Everything is finished (account opened or loan created).
    DONE
}