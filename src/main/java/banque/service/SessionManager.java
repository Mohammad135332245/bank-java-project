package banque.service;

import banque.dao.ClientDao;
import java.util.concurrent.Semaphore;

public class SessionManager {
    private final Semaphore places = new Semaphore(20);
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
}