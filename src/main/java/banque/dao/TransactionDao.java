package banque.dao;

import banque.model.Transaction;
import banque.model.TransactionStatus;
import banque.model.TransactionType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class TransactionDao {

    // Enregistre une opération dans la table operation
    public void save(Transaction t) {
        String sql = "INSERT INTO operation "
                + "(type, from_account, to_account, amount, status, reason, thread_name, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        Connection c = null;
        try {
            c = Db.borrow();                                        // 1. emprunter une connexion
            try (PreparedStatement ps = c.prepareStatement(sql)) {  // 2. préparer la requête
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
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (c != null) {
                Db.giveBack(c);                                     // 3. rendre la connexion
            }
        }
    }

    // Historique d'un compte : les plus récentes opérations en premier
    public List<Transaction> findByAccount(long accountId) {
        String sql = "SELECT * FROM operation WHERE from_account = ? OR to_account = ? ORDER BY id DESC";
        List<Transaction> list = new ArrayList<>();
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, accountId);
                ps.setLong(2, accountId);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    list.add(fromRow(rs));
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (c != null) {
                Db.giveBack(c);
            }
        }
        return list;
    }

    // Toutes les opérations de la banque
    public List<Transaction> findAll() {
        String sql = "SELECT * FROM operation ORDER BY id";
        List<Transaction> list = new ArrayList<>();
        Connection c = null;
        try {
            c = Db.borrow();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    list.add(fromRow(rs));
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (c != null) {
                Db.giveBack(c);
            }
        }
        return list;
    }

    // Transforme une ligne de la base en objet Transaction
    private Transaction fromRow(ResultSet rs) throws Exception {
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