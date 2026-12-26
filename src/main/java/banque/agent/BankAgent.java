package banque.agent;

import java.util.concurrent.BlockingQueue;

// Base class for bank worker threads (account creators, loan agents, etc.).
// Implements Runnable so each agent can run on its own thread.
public abstract class BankAgent<T> implements Runnable {
    // Both are final: an agent keeps the same name and watches the same queue for its whole life.
    protected final String name;
    // The queue this agent pulls requests from (it sleeps when empty and wakes up when a request arrives).
    protected final BlockingQueue<T> queue;

    public BankAgent(String name, BlockingQueue<T> queue) {
        this.name = name;
        this.queue = queue;
    }

    // No setters because both values are final.
    public String getName() { return name; }

    public BlockingQueue<T> getQueue() { return queue; }
}