package banque.console;

import banque.model.Session;
import banque.model.SimulationReport;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class ConsoleMenu {

    private ExecutorService background;
    private Future<SimulationReport> lastRun;
    private Session current;

    public ConsoleMenu() {
        this.background = Executors.newSingleThreadExecutor();
    }

    public ExecutorService getBackground() { return background; }

    public Future<SimulationReport> getLastRun() { return lastRun; }
    public void setLastRun(Future<SimulationReport> lastRun) { this.lastRun = lastRun; }

    public Session getCurrent() { return current; }
    public void setCurrent(Session current) { this.current = current; }
}