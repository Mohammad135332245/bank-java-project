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

    public boolean updateCash(Connection c, BigDecimal delta) {
        String sql = "UPDATE vault SET cash = cash + ? WHERE id = 1 AND cash + ? >= 0";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setBigDecimal(1, delta);
            ps.setBigDecimal(2, delta);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new RuntimeException("Erreur updateCash", e);
        }
    }
}
