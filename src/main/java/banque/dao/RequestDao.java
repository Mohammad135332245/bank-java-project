package banque.dao;

import banque.model.AccountRequest;
import banque.model.AccountType;
import banque.model.Client;
import banque.model.CurrentAccount;
import banque.model.LoanRequest;
import banque.model.Request;
import banque.model.RequestStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class RequestDao {

    // Layer 1 (JVM): prevents duplicate threads in this process from racing on the same ID.
    private final Set<Long> claimingIds = ConcurrentHashMap.newKeySet();
    
    //Inserts a new AccountRequest or LoanRequest into the request table.
    //@param c active database connection managed by the caller
    //@param r the request to persist
    //@return the auto-generated request ID
 
    public long save(Connection c, Request r) {
        String sql = "INSERT INTO request (type, client_id, status, handled_by, created_at, "
                   + "account_type, initial_deposit, account_id, amount, months) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setLong(2, r.getClient().getId());
            stmt.setString(3, r.getStatus().name());
            stmt.setString(4, r.getHandledBy());
            stmt.setTimestamp(5, Timestamp.valueOf(r.getCreatedAt()));

            if (r instanceof AccountRequest ar) {
                stmt.setString(1, "ACCOUNT");
                stmt.setString(6, ar.getType().name());
                stmt.setBigDecimal(7, ar.getInitialDeposit());
                stmt.setNull(8, Types.BIGINT);
                stmt.setNull(9, Types.DECIMAL);
                stmt.setNull(10, Types.INTEGER);
            } else if (r instanceof LoanRequest lr) {
                stmt.setString(1, "LOAN");
                stmt.setNull(6, Types.VARCHAR);
                stmt.setNull(7, Types.DECIMAL);
                stmt.setLong(8, lr.getAccount().getId());
                stmt.setBigDecimal(9, lr.getAmount());
                stmt.setInt(10, lr.getMonths());
            } else {
                throw new IllegalArgumentException("Unknown request type: " + r.getClass().getSimpleName());
            }

            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("Saving request succeeded, but no ID was returned.");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save request", e);
        }
    }
   // Atomically claims a pending request for an agent using a two-layer guard:
   //an in-JVM in-flight set and a conditional SQL UPDATE.
   // @param c active database connection managed by the caller
   // @param id ID of the request to claim
   // @param agent identifier of the agent claiming the request
   // @return true if this call successfully claimed the request, false otherwise
    public boolean claim(Connection c, long id, String agent) {
        if (!claimingIds.add(id)) {
            return false;
        }

        String sql = "UPDATE request SET handled_by = ?, status = 'VALIDATED' "
                   + "WHERE id = ? AND handled_by IS NULL AND status = 'PENDING'";

        try (PreparedStatement stmt = c.prepareStatement(sql)) {
            stmt.setString(1, agent);
            stmt.setLong(2, id);
            return stmt.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to claim request " + id, e);
        } finally {
            claimingIds.remove(id);
        }
    }
    
    // Updates the workflow status of an existing request.
    //@param c active database connection managed by the caller
    // @param id ID of the request to update
    //@param s the new status to set
    public void updateStatus(Connection c, long id, RequestStatus s) {
        String sql = "UPDATE request SET status = ? WHERE id = ?";

        try (PreparedStatement stmt = c.prepareStatement(sql)) {
            stmt.setString(1, s.name());
            stmt.setLong(2, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update status for request " + id, e);
        }
    }
    //Retrieves all pending requests, sorted oldest-first by creation timestamp.
    //@param c active database connection managed by the caller
    //@return list of pending Request objects
 
    public List<Request> findPending(Connection c) {
        String sql = "SELECT * FROM request WHERE status = 'PENDING'";
        List<Request> results = new ArrayList<>();

        try (PreparedStatement stmt = c.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                results.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load pending requests", e);
        }
        // RequestDao.findPending(Connection c) method,
        // it tells Java how to sort createdAt dates without crashing if any of them are null:
        return results.stream()
                .filter(req -> req.getStatus() == RequestStatus.PENDING)
                .sorted(Comparator.comparing(
                        Request::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .collect(Collectors.toList());
    }
   
    //Maps a ResultSet row from the request table to an AccountRequest or LoanRequest.
    //@param rs positioned ResultSet row
    //@return the hydrated Request instance
    //@throws SQLException if a column read fails
    
   private Request mapRow(Connection c, ResultSet rs) throws SQLException {
    long id = rs.getLong("id");
    String type = rs.getString("type");
    long clientId = rs.getLong("client_id");

    Client client = clientDao.findById(c, clientId); // replace null

    Request request;
    if ("ACCOUNT".equals(type)) {
        AccountType accountType = AccountType.valueOf(rs.getString("account_type"));
        request = new AccountRequest(id, client, accountType, rs.getBigDecimal("initial_deposit"));
    } else {
        long accountId = rs.getLong("account_id");
        CurrentAccount account = (CurrentAccount) accountDao.findById(c, accountId); // replace null
        request = new LoanRequest(id, client, account, rs.getBigDecimal("amount"), rs.getInt("months"));
    }

    request.setStatus(RequestStatus.valueOf(rs.getString("status")));
    request.setHandledBy(rs.getString("handled_by"));
    return request;
}
}