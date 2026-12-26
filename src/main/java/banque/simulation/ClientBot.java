package banque.simulation;

import banque.model.OpResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;

public class ClientBot implements Callable<List<OpResult>> {

    private String login;
    private String password;
    private CountDownLatch startLine;

    public ClientBot(String login, String password, CountDownLatch startLine) {
        this.login = login;
        this.password = password;
        this.startLine = startLine;
    }

    public String getLogin() { return login; }
    public void setLogin(String login) { this.login = login; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public CountDownLatch getStartLine() { return startLine; }
    public void setStartLine(CountDownLatch startLine) { this.startLine = startLine; }

    @Override
    public List<OpResult> call() {
        // TODO
        return new ArrayList<>();
    }
}