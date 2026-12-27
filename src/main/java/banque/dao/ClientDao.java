package banque.dao;

import banque.model.Client;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class ClientDao {

    public Client findByLogin(String login) {
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM client WHERE login = ?")) {
                ps.setString(1, login);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur findByLogin", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrompu", e);
        } finally {
            Db.giveBack(c);
        }
    }

    public Client findById(long id) {
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM client WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur findById", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrompu", e);
        } finally {
            Db.giveBack(c);
        }
    }

    public void updateFailedAttempts(long id, int n) {
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement("UPDATE client SET failed_attempts = ? WHERE id = ?")) {
                ps.setInt(1, n);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur updateFailedAttempts", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrompu", e);
        } finally {
            Db.giveBack(c);
        }
    }

    private Client map(ResultSet rs) throws SQLException {
        return new Client(
                rs.getLong("id"),
                rs.getString("cin"),
                rs.getString("full_name"),
                rs.getString("login"),
                rs.getString("password_hash"),
                rs.getBigDecimal("monthly_salary"),
                rs.getInt("failed_attempts"));
    }
}
