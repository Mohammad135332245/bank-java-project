package banque.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

public class Db {

    // 1) Paramètres de connexion (XAMPP)
    private static final String URL = "jdbc:mariadb://localhost:3306/banque?sslMode=disable";
    private static final String USER = "root";
    private static final String PASSWORD = "";
    private static final int POOL_SIZE = 10;

    // 2) Le pool : une file bloquante de connexions
    private static final BlockingQueue<Connection> pool = new ArrayBlockingQueue<>(POOL_SIZE);

    // 3) Bloc static : exécuté UNE seule fois, au premier usage de Db
    static {
        try {
            for (int i = 0; i < POOL_SIZE; i++) {
                pool.add(DriverManager.getConnection(URL, USER, PASSWORD));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Connexion à la base impossible : " + e.getMessage(), e);
        }
    }

    // 4) Constructeur privé : on n'écrit jamais new Db()
    private Db() {
    }

    // 5) Emprunter une connexion (attend si aucune n'est libre)
    public static Connection borrow() throws InterruptedException {
        return pool.take();
    }

    // 6) Rendre la connexion au pool
    public static void giveBack(Connection c) {
        if (c == null) return;
        try {
            if (!c.getAutoCommit()) {
                c.rollback();          // annule une transaction oubliée
                c.setAutoCommit(true); // remet la connexion dans l'état normal
            }
        } catch (SQLException e) {
            System.err.println("Problème en rendant la connexion : " + e.getMessage());
        }
        pool.offer(c);
    }

    // 7) Fermer toutes les connexions (à la fin du programme)
    public static void closeAll() {
        for (Connection c : pool) {
            try {
                c.close();
            } catch (SQLException ignored) {
            }
        }
        pool.clear();
    }
}