package banque.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class VaultDao {

    public BigDecimal getCash(Connection c) {
        try {
            try (PreparedStatement ps = c.prepareStatement("SELECT cash FROM vault WHERE id = 1");
                 ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalStateException("Coffre introuvable");
                }
                return rs.getBigDecimal("cash");
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur getCash", e);
        }
    }

    public void updateCash(Connection c, BigDecimal delta) {
        try {
            try (PreparedStatement ps = c.prepareStatement("UPDATE vault SET cash = cash + ? WHERE id = 1")) {
                ps.setBigDecimal(1, delta);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur updateCash", e);
        }
    }
}
