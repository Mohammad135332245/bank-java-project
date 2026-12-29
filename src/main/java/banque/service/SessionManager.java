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
            // It gets Java's SHA-256 tool.
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // It turns the password into bytes and hashes them.
            byte[] bytes = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            // It returns the result as text. The database stores this hash, not the real password.
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    // Comptes joints : chaque propriétaire a son propre login et sa propre session.
    // Le blocage après 3 échecs concerne la personne, pas le compte joint.
    // Les deux propriétaires peuvent être connectés en même temps.
    // Le plafond journalier est partagé et vérifié au retrait, pas à la connexion.
    public synchronized Session login(String login, String password) {
        // 1. If the login or password is missing, return null.
        if (login == null || password == null) {
            return null;
        }
        // 2. Borrow a connection and look for the client.
        Connection c = null;
        try {
            c = Db.borrow();
            Client client = clientDao.findByLogin(c, login);
            // 3. If there's no such client, or they have 3 failed attempts, return null.
            if (client == null || client.getFailedAttempts() >= 3) {
                return null;
            }
            // 4. Compare the hash of the typed password with the stored one. If they differ, add 1 to the failed attempts.
            if (!client.getPasswordHash().equals(hash(password))) {
                int attempts = client.getFailedAttempts() + 1;
                clientDao.updateFailedAttempts(c, client.getId(), attempts);
                return null;
            }
            // 5. If the client is already connected, return null.
            if (isConnected(client.getLogin())) {
                return null;
            }
            // 6. Get the ids of the client's accounts.
            List<Long> accountIds = accountDao.findByOwner(c, client.getId()).stream()
                    .map(Account::getId)
                    .toList();
            // 7. Reset the failed attempts to 0.
            clientDao.updateFailedAttempts(c, client.getId(), 0);
            client.setFailedAttempts(0);
            // 8. tryAcquire() takes one of the 20 places, or refuses without waiting.
            if (!places.tryAcquire()) {
                return null;
            }
            // 9. Remember the client as connected and return the Session.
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
        // Remove the client from the connected list and free their place.
        if (s != null && connected.remove(s.client().getLogin())) {
            places.release();
        }
    }

    public synchronized boolean isConnected(String login) {
        // Return true if this login is already connected.
        return connected.contains(login);
    }
}
