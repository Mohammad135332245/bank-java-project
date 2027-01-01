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
import java.sql.Statement;
import java.sql.Types;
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
    /**
     * Remet a zero les compteurs de retraits : le nombre du mois (epargne)
     * et le total du jour (joint). Appelee par DailyJobs.
     * @return le nombre de lignes touchees
     */
    public int resetWithdrawalCounters(Connection c) throws SQLException {
        String sql = """
                UPDATE account
                SET withdrawals_this_month = CASE WHEN type = 'SAVINGS'
                        THEN 0 ELSE withdrawals_this_month END,
                    withdrawn_today = CASE WHEN type = 'JOINT'
                        THEN 0 ELSE withdrawn_today END
                """;

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }
    /**
     * Cree un compte ET le relie a son proprietaire, dans une seule transaction.
     * @return le compte cree (avec son id et son numero ACC-xxxx)
     */
    public Account create(Connection c, AccountType type, BigDecimal initialDeposit, long clientId)
            throws SQLException {
        String insertAccount = """
                INSERT INTO account (number, type, balance,
                                     interest_rate, max_withdrawals, withdrawals_this_month,
                                     overdraft_limit, daily_limit, withdrawn_today)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String updateNumber = "UPDATE account SET number = CONCAT('ACC-', LPAD(id, 4, '0')) WHERE id = ?";
        String insertOwner = "INSERT INTO account_owner (account_id, client_id) VALUES (?, ?)";

        boolean oldAutoCommit = c.getAutoCommit();
        c.setAutoCommit(false);                       // debut de la transaction
        try {
            // 1) creer le compte
            long newId;
            try (PreparedStatement ps = c.prepareStatement(insertAccount, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, "TMP-" + java.util.UUID.randomUUID().toString().substring(0, 16));
                ps.setString(2, type.name());
                ps.setBigDecimal(3, initialDeposit);
                ps.setNull(4, Types.DECIMAL);         // interest_rate
                ps.setNull(5, Types.INTEGER);         // max_withdrawals
                ps.setNull(6, Types.INTEGER);         // withdrawals_this_month
                ps.setNull(7, Types.DECIMAL);         // overdraft_limit
                ps.setNull(8, Types.DECIMAL);         // daily_limit
                ps.setNull(9, Types.DECIMAL);         // withdrawn_today
                switch (type) {
                    case SAVINGS -> {
                        ps.setBigDecimal(4, new BigDecimal("0.0300"));
                        ps.setInt(5, 3);
                        ps.setInt(6, 0);
                    }
                    case CURRENT -> ps.setBigDecimal(7, new BigDecimal("500.00"));
                    case JOINT -> {
                        ps.setBigDecimal(8, new BigDecimal("2000.00"));
                        ps.setBigDecimal(9, BigDecimal.ZERO);
                    }
                }
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    newId = keys.getLong(1);
                }
            }

            // 2) donner le vrai numero ACC-xxxx
            try (PreparedStatement ps = c.prepareStatement(updateNumber)) {
                ps.setLong(1, newId);
                ps.executeUpdate();
            }

            // 3) relier le compte a son proprietaire
            try (PreparedStatement ps = c.prepareStatement(insertOwner)) {
                ps.setLong(1, newId);
                ps.setLong(2, clientId);
                ps.executeUpdate();
            }

            c.commit();                               // tout est bon : on enregistre
            return findById(c, newId);
        } catch (SQLException e) {
            c.rollback();                             // une erreur : on annule tout
            throw e;
        } finally {
            c.setAutoCommit(oldAutoCommit);           // on remet la connexion comme avant
        }
    }
    /**
     * Verrouille deux comptes dans la base (SELECT ... FOR UPDATE),
     * toujours dans l'ordre croissant des id, pour eviter les interblocages.
     * A appeler pendant une transaction (autoCommit = false), par exemple dans un virement.
     */
    public void lockInOrder(Connection c, long id1, long id2) throws SQLException {
        if (c.getAutoCommit()) {
            throw new IllegalStateException("lockInOrder doit etre appelee dans une transaction (autoCommit = false)");
        }

        long first = Math.min(id1, id2);     // le plus petit id
        long second = Math.max(id1, id2);    // le plus grand id

        String sql = "SELECT id FROM account WHERE id = ? FOR UPDATE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, first);
            ps.executeQuery().close();       // verrouille le premier compte

            if (second != first) {
                ps.setLong(1, second);
                ps.executeQuery().close();   // puis le second
            }
        }
    }

}