package banque.dao;

import banque.model.Client;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class ClientDao {

    public Client findByLogin(Connection c, String login) {
        try {
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM client WHERE login = ?")) {
                ps.setString(1, login);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur findByLogin", e);
        }
    }

    public Client findById(Connection c, long id) {
        try {
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM client WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur findById", e);
        }
    }

    public void updateFailedAttempts(Connection c, long id, int n) {
        try {
            try (PreparedStatement ps = c.prepareStatement("UPDATE client SET failed_attempts = ? WHERE id = ?")) {
                ps.setInt(1, n);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur updateFailedAttempts", e);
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
