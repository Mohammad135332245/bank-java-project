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

        return results.stream()
                .filter(req -> req.getStatus() == RequestStatus.PENDING)
                .sorted(Comparator.comparing(
                        Request::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .collect(Collectors.toList());
    }

    private Request mapRow(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        String type = rs.getString("type");
       

        // TODO: replace null Client/CurrentAccount with real lookups once ClientDao/AccountDao are merged.
        Client client = null;

        Request request;
        if ("ACCOUNT".equals(type)) {
            AccountType accountType = AccountType.valueOf(rs.getString("account_type"));
            request = new AccountRequest(id, client, accountType, rs.getBigDecimal("initial_deposit"));
        } else {
            CurrentAccount account = null;
            request = new LoanRequest(id, client, account, rs.getBigDecimal("amount"), rs.getInt("months"));
        }

        request.setStatus(RequestStatus.valueOf(rs.getString("status")));
        request.setHandledBy(rs.getString("handled_by"));
     
   
        return request;
    }
}