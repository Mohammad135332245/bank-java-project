package banque.service;

import banque.dao.AccountDao;
import banque.dao.ClientDao;
import banque.dao.Db;
import banque.model.Account;
import banque.model.Client;
import banque.model.Session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Semaphore;

public class SessionManager {
    private final Semaphore places = new Semaphore(20);
    private final Set<String> connected = new HashSet<>();
    private final AccountDao accountDao = new AccountDao();
    private ClientDao clientDao;

    public SessionManager(ClientDao clientDao) {
        this.clientDao = clientDao;
    }

    public ClientDao getClientDao() {
        return clientDao;
    }

    public void setClientDao(ClientDao clientDao) {
        this.clientDao = clientDao;
    }

    public static String hash(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    public synchronized Session login(String login, String password) {
        if (login == null || password == null) {
            return null;
        }
        Connection c = null;
        try {
            c = Db.borrow();
            Client client = clientDao.findByLogin(c, login);
            if (client == null || client.getFailedAttempts() >= 3) {
                return null;
            }
            if (!client.getPasswordHash().equals(hash(password))) {
                int attempts = client.getFailedAttempts() + 1;
                clientDao.updateFailedAttempts(c, client.getId(), attempts);
                return null;
            }
            if (isConnected(client.getLogin())) {
                return null;
            }
            List<Long> accountIds = accountDao.findByOwner(c, client.getId()).stream()
                    .map(Account::getId)
                    .toList();
            clientDao.updateFailedAttempts(c, client.getId(), 0);
            client.setFailedAttempts(0);
            if (!places.tryAcquire()) {
                return null;
            }
            connected.add(client.getLogin());
            return new Session(client, accountIds);
        } catch (SQLException e) {
            throw new RuntimeException("Erreur login", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            Db.giveBack(c);
        }
    }

    public synchronized void logout(Session s) {
        if (s != null && connected.remove(s.client().getLogin())) {
            places.release();
        }
    }

    public synchronized boolean isConnected(String login) {
        return connected.contains(login);
    }
}
