package banque.dao;

import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class TransactionDao {

    // Enregistre une opération dans la table operation
    public void save(Connection c, Transaction t) throws SQLException {
        String sql = "INSERT INTO operation "
                + "(type, from_account, to_account, amount, status, reason, thread_name, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, t.getType().name());
            ps.setObject(2, t.getFromAccountId() == 0 ? null : t.getFromAccountId());  // 0 = pas de compte, donc NULL
            ps.setObject(3, t.getToAccountId() == 0 ? null : t.getToAccountId());
            ps.setBigDecimal(4, t.getAmount());
            ps.setString(5, t.getStatus().name());
            ps.setString(6, t.getReason());
            ps.setString(7, t.getThreadName());
            ps.setTimestamp(8, Timestamp.valueOf(t.getCreatedAt()));
            ps.executeUpdate();
        }
    }

    // Historique d'un compte : les plus récentes opérations en premier
    public List<Transaction> findByAccount(Connection c, long accountId) throws SQLException {
        String sql = "SELECT * FROM operation WHERE from_account = ? OR to_account = ? ORDER BY id DESC";
        List<Transaction> list = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, accountId);
            ps.setLong(2, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(fromRow(rs));
                }
            }
        }
        return list;
    }

    // Toutes les opérations de la banque
    public List<Transaction> findAll(Connection c) throws SQLException {
        String sql = "SELECT * FROM operation ORDER BY id";
        List<Transaction> list = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(fromRow(rs));
            }
        }
        return list;
    }

    // Transforme une ligne de la base en objet Transaction
    private Transaction fromRow(ResultSet rs) throws SQLException {
        return new Transaction(
                rs.getLong("id"),
                TransactionType.valueOf(rs.getString("type")),
                rs.getLong("from_account"),
                rs.getLong("to_account"),
                rs.getBigDecimal("amount"),
                TransactionStatus.valueOf(rs.getString("status")),
                rs.getString("reason"),
                rs.getString("thread_name"),
                rs.getTimestamp("created_at").toLocalDateTime());
    }
}