package banque.simulation;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SimulationRunner {

    private int clientThreads;
    private int operations;
    private long seed;
    private ExecutorService botPool;
    private CountDownLatch startLine;

    public SimulationRunner(int clientThreads, int operations, long seed) {
        this.clientThreads = clientThreads;
        this.operations = operations;
        this.seed = seed;
        this.botPool = Executors.newFixedThreadPool(clientThreads);
        this.startLine = new CountDownLatch(1);
    }

    public int getClientThreads() { return clientThreads; }
    public void setClientThreads(int clientThreads) { this.clientThreads = clientThreads; }

    public int getOperations() { return operations; }
    public void setOperations(int operations) { this.operations = operations; }

    public long getSeed() { return seed; }
    public void setSeed(long seed) { this.seed = seed; }

    public ExecutorService getBotPool() { return botPool; }

    public CountDownLatch getStartLine() { return startLine; }
}