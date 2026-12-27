package banque.dao;

import banque.model.Account;
import banque.model.AccountStatus;
import banque.model.AccountType;
import banque.model.CurrentAccount;
import banque.model.JointAccount;
import banque.model.SavingsAccount;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class AccountDao {

    public Account findById(Connection c, long id) throws SQLException {
        String sql = "SELECT * FROM account WHERE id = ?";

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    private Account mapRow(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        String number = rs.getString("number");
        BigDecimal balance = rs.getBigDecimal("balance");
        AccountStatus status = AccountStatus.valueOf(rs.getString("status"));
        AccountType type = AccountType.valueOf(rs.getString("type"));

        return switch (type) {
            case SAVINGS -> {
                SavingsAccount s = new SavingsAccount(id, number, balance, status,
                        rs.getBigDecimal("interest_rate"),
                        rs.getInt("max_withdrawals"));
                s.setWithdrawalsThisMonth(rs.getInt("withdrawals_this_month"));
                yield s;
            }

            case CURRENT -> new CurrentAccount(id, number, balance, status,
                    rs.getBigDecimal("overdraft_limit"));

            case JOINT -> {
                JointAccount j = new JointAccount(id, number, balance, status,
                        rs.getBigDecimal("daily_limit"));
                j.setWithdrawnToday(rs.getBigDecimal("withdrawn_today"));
                yield j;
            }
        };
    }

    public List<Account> findByOwner(Connection c, long clientId) throws SQLException {
        String sql = """
            SELECT a.*
            FROM account a
            JOIN account_owner ao ON ao.account_id = a.id
            WHERE ao.client_id = ?
            """;

        List<Account> accounts = new ArrayList<>();

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, clientId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    accounts.add(mapRow(rs));
                }
            }
        }
        return accounts;
    }
    public List<Account> findAll(Connection c) throws SQLException {
        List<Account> accounts = new ArrayList<>();
        String sql = """
               SELECT *
               From account
               """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    accounts.add(mapRow(rs));
                }
            }

    }
        return accounts;

}
    public boolean deposit(Connection c, long id, BigDecimal amount) throws SQLException {
        String sql = """
                UPDATE account
                SET balance = balance + ?
                WHERE id = ? AND status = 'ACTIVE'
                """;

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount);
            ps.setLong(2, id);
            return ps.executeUpdate() == 1;
        }
    }
    /**
     * Retrait atomique : verifie les regles ET retire l'argent en UNE seule requete.
     * Deux threads (ou deux consoles) ne peuvent pas rendre le solde invalide.
     * @return true si le retrait est fait, false s'il est refuse
     */
    public boolean withdrawAtomic(Connection c, long id, BigDecimal amount) throws SQLException {
        String sql = """
                UPDATE account
                SET balance = balance - ?,
                    withdrawals_this_month = CASE WHEN type = 'SAVINGS'
                        THEN COALESCE(withdrawals_this_month, 0) + 1
                        ELSE withdrawals_this_month END,
                    withdrawn_today = CASE WHEN type = 'JOINT'
                        THEN COALESCE(withdrawn_today, 0) + ?
                        ELSE withdrawn_today END
                WHERE id = ?
                  AND status = 'ACTIVE'
                  AND balance + COALESCE(overdraft_limit, 0) >= ?
                  AND (type <> 'SAVINGS' OR COALESCE(withdrawals_this_month, 0) < max_withdrawals)
                  AND (type <> 'JOINT' OR COALESCE(withdrawn_today, 0) + ? <= daily_limit)
                """;

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount);   // balance - ?
            ps.setBigDecimal(2, amount);   // withdrawn_today + ?
            ps.setLong(3, id);             // id = ?
            ps.setBigDecimal(4, amount);   // solde + decouvert >= ?
            ps.setBigDecimal(5, amount);   // plafond journalier
            return ps.executeUpdate() == 1;
        }
    }
    /**
     * Ajoute un mois d'interets a tous les comptes epargne actifs.
     * Appelee par DailyJobs (un passage = un mois).
     * @return le nombre de comptes qui ont recu des interets
     */
    public int addInterestToSavings(Connection c) throws SQLException {
        String sql = """
                UPDATE account
                SET balance = balance + ROUND(balance * interest_rate / 12, 2)
                WHERE type = 'SAVINGS'
                  AND status = 'ACTIVE'
                  AND balance > 0
                """;

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

}