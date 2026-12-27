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
import java.util.stream.Collectors;

public class LoanDao {
   // Saves a brand-new approved loan 
   // into the loan table and returns its database-generated ID.
   // @param c active database connection managed by the caller
   // @param l the loan to persist
   //@return the auto-generated loan ID
    public long save(Connection c, Loan l) {
        String sql = "INSERT INTO loan (client_id, account_id, principal, remaining, annual_rate) "
                   + "VALUES (?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setLong(1, l.getClient().getId());
            stmt.setLong(2, l.getAccount().getId());
            stmt.setBigDecimal(3, l.getPrincipal());
            stmt.setBigDecimal(4, l.getRemaining());
            stmt.setBigDecimal(5, l.getAnnualRate());

            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("Saving loan succeeded, but no ID was returned.");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save loan", e);
        }
    }
    //Fetches every loan that hasn't been paid off yet, 
    //sorted from biggest balance to smallest.
    //@param c active database connection managed by the caller
    //@return list of active Loan objects
    public List<Loan> findActive(Connection c) {
        String sql = "SELECT * FROM loan WHERE remaining > 0";
        List<Loan> loans = new ArrayList<>();

        try (PreparedStatement stmt = c.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
             long clientId = rs.getLong("client_id");
             long accountId = rs.getLong("account_id");

             Client client = clientDao.findById(c, clientId); // replace null
             CurrentAccount account = (CurrentAccount) accountDao.findById(c, accountId); // replace null

            Loan loan = new Loan(
             rs.getLong("id"),
             client,
             account,
             rs.getBigDecimal("principal"),
             rs.getBigDecimal("annual_rate")
            );
             loan.setRemaining(rs.getBigDecimal("remaining"));
             loans.add(loan);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load active loans", e);
        }

        return loans.stream()
                .filter(l -> l.getRemaining() != null && l.getRemaining().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(Loan::getRemaining).reversed())
                .collect(Collectors.toList());
    }
   //Updates how much money is still owed 
   //on a specific loan after a client makes a payment.
   //@param c active database connection managed by the caller
   //@param id ID of the loan to update
   //@param remaining the new remaining balance
 
    public void updateRemaining(Connection c, long id, BigDecimal remaining) {
        String sql = "UPDATE loan SET remaining = ? WHERE id = ?";

        try (PreparedStatement stmt = c.prepareStatement(sql)) {
            stmt.setBigDecimal(1, remaining);
            stmt.setLong(2, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update remaining balance for loan " + id, e);
        }
    }
}