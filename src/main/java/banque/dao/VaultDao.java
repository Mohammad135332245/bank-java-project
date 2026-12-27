package banque.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class VaultDao {

    public BigDecimal getCash() {
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement("SELECT cash FROM vault WHERE id = 1");
                 ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalStateException("Coffre introuvable");
                }
                return rs.getBigDecimal("cash");
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur getCash", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrompu", e);
        } finally {
            Db.giveBack(c);
        }
    }

    public void updateCash(BigDecimal delta) {
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement("UPDATE vault SET cash = cash + ? WHERE id = 1")) {
                ps.setBigDecimal(1, delta);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur updateCash", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Thread interrompu", e);
        } finally {
            Db.giveBack(c);
        }
    }
}
