package banque.dao;

import banque.model.Client;
import banque.model.CurrentAccount;
import banque.model.Loan;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class LoanDao {

    private final ClientDao clientDao = new ClientDao();
    private final AccountDao accountDao = new AccountDao();

    /**
     * Inserts a new loan record into the loan table.
     * @param c active database connection managed by the caller
     * @param l the loan to persist
     * @return the auto-generated loan ID
     */
    public long save(Connection c, Loan l) throws SQLException {
        String sql = "INSERT INTO loan (client_id, account_id, principal, remaining, annual_rate, months) VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setLong(1, l.getClient().getId());
            stmt.setLong(2, l.getAccount().getId());
            stmt.setBigDecimal(3, l.getPrincipal());
            stmt.setBigDecimal(4, l.getRemaining());
            stmt.setBigDecimal(5, l.getAnnualRate());
            stmt.setInt(6, l.getMonths());

            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("Creating loan failed, no ID obtained.");
            }
        }
    }

    /**
     * Retrieves all active loans (remaining balance > 0), 
     * sorted by largest remaining balance first.
     * @param c active database connection managed by the caller
     * @return list of active Loan objects
     */
    public List<Loan> findActive(Connection c) throws SQLException {
        String sql = "SELECT * FROM loan WHERE remaining > 0";
        List<Loan> loans = new ArrayList<>();

        try (PreparedStatement stmt = c.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                Client client = clientDao.findById(c, rs.getLong("client_id"));
                CurrentAccount account = (CurrentAccount) accountDao.findById(c, rs.getLong("account_id"));

                Loan loan = new Loan(
                        rs.getLong("id"),
                        client,
                        account,
                        rs.getBigDecimal("principal"),
                        rs.getBigDecimal("annual_rate")
                );
                loan.setRemaining(rs.getBigDecimal("remaining"));
                loan.setMonths(rs.getInt("months"));
                loans.add(loan);
            }
        }

        return loans.stream()
                .filter(l -> l.getRemaining() != null && l.getRemaining().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(Loan::getRemaining).reversed())
                .toList();
    }

    /**
     * Updates the remaining balance of an existing loan.
     * @param c active database connection managed by the caller
     * @param id ID of the loan to update
     * @param remaining the new remaining balance
     */
    public void updateRemaining(Connection c, long id, BigDecimal remaining) throws SQLException {
        String sql = "UPDATE loan SET remaining = ? WHERE id = ?";

        try (PreparedStatement stmt = c.prepareStatement(sql)) {
            stmt.setBigDecimal(1, remaining);
            stmt.setLong(2, id);
            stmt.executeUpdate();
        }
    }
}