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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class RequestDao {

    private final ClientDao clientDao = new ClientDao();
    private final AccountDao accountDao = new AccountDao();
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    /**
     * Inserts a new AccountRequest or LoanRequest into the request table.
     * @param c active database connection managed by the caller
     * @param r the request to persist
     * @return the auto-generated request ID
     */
    public long save(Connection c, Request r) throws SQLException {
        String sql = "INSERT INTO request " +
                "(type, client_id, status, handled_by, created_at, account_type, initial_deposit, account_id, amount, months) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (r instanceof AccountRequest ar) {
                stmt.setString(1, "ACCOUNT");
                stmt.setLong(2, ar.getClient().getId());
                stmt.setString(3, ar.getStatus().name());
                stmt.setString(4, ar.getHandledBy());
                stmt.setTimestamp(5, Timestamp.valueOf(ar.getCreatedAt()));
                stmt.setString(6, ar.getAccountType().name());
                stmt.setBigDecimal(7, ar.getInitialDeposit());
                stmt.setNull(8, java.sql.Types.BIGINT);
                stmt.setNull(9, java.sql.Types.DECIMAL);
                stmt.setNull(10, java.sql.Types.INTEGER);
            } else if (r instanceof LoanRequest lr) {
                stmt.setString(1, "LOAN");
                stmt.setLong(2, lr.getClient().getId());
                stmt.setString(3, lr.getStatus().name());
                stmt.setString(4, lr.getHandledBy());
                stmt.setTimestamp(5, Timestamp.valueOf(lr.getCreatedAt()));
                stmt.setNull(6, java.sql.Types.VARCHAR);
                stmt.setNull(7, java.sql.Types.DECIMAL);
                stmt.setLong(8, lr.getAccount().getId());
                stmt.setBigDecimal(9, lr.getAmount());
                stmt.setInt(10, lr.getMonths());
            } else {
                throw new IllegalArgumentException("Unsupported Request subtype: " + r.getClass().getName());
            }

            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("Creating request failed, no ID obtained.");
            }
        }
    }

    /**
     * Atomically claims a pending request for an agent using a two-layer guard:
     * an in-JVM in-flight set and a conditional SQL UPDATE.
     * @param c active database connection managed by the caller
     * @param id ID of the request to claim
     * @param agent identifier of the agent claiming the request
     * @return true if this call successfully claimed the request, false otherwise
     */
    public boolean claim(Connection c, long id, String agent) throws SQLException {
        if (!inFlight.add(id)) {
            return false;
        }
        try {
            String sql = "UPDATE request SET status = ?, handled_by = ? WHERE id = ? AND status = ?";
            try (PreparedStatement stmt = c.prepareStatement(sql)) {
                stmt.setString(1, RequestStatus.IN_PROGRESS.name());
                stmt.setString(2, agent);
                stmt.setLong(3, id);
                stmt.setString(4, RequestStatus.PENDING.name());
                return stmt.executeUpdate() == 1;
            }
        } finally {
            inFlight.remove(id);
        }
    }

    /**
     * Updates the workflow status of an existing request.
     * @param c active database connection managed by the caller
     * @param id ID of the request to update
     * @param s the new status to set
     */
    public void updateStatus(Connection c, long id, RequestStatus s) throws SQLException {
        String sql = "UPDATE request SET status = ? WHERE id = ?";
        try (PreparedStatement stmt = c.prepareStatement(sql)) {
            stmt.setString(1, s.name());
            stmt.setLong(2, id);
            stmt.executeUpdate();
        }
    }

    /**
     * Retrieves all pending requests, sorted oldest-first by creation timestamp.
     * @param c active database connection managed by the caller
     * @return list of pending Request objects
     */
    public List<Request> findPending(Connection c) throws SQLException {
        String sql = "SELECT * FROM request WHERE status = ?";
        List<Request> results = new ArrayList<>();

        try (PreparedStatement stmt = c.prepareStatement(sql)) {
            stmt.setString(1, RequestStatus.PENDING.name());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(mapRow(c, rs));
                }
            }
        }

        results.sort(Comparator.comparing(
                Request::getCreatedAt,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));
        return results;
    }

    /**
     * Maps a ResultSet row from the request table 
     * to an AccountRequest or LoanRequest.
     * @param c active database connection for related lookups
     * @param rs positioned ResultSet row
     * @return the hydrated Request instance
     * @throws SQLException if a column read fails
     */
    private Request mapRow(Connection c, ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        String type = rs.getString("type");
        Client client = clientDao.findById(c, rs.getLong("client_id"));

        Request request;
        if ("ACCOUNT".equals(type)) {
            AccountType accountType = AccountType.valueOf(rs.getString("account_type"));
            request = new AccountRequest(id, client, accountType, rs.getBigDecimal("initial_deposit"));
        } else {
            CurrentAccount account = (CurrentAccount) accountDao.findById(c, rs.getLong("account_id"));
            request = new LoanRequest(id, client, account, rs.getBigDecimal("amount"), rs.getInt("months"));
        }

        request.setStatus(RequestStatus.valueOf(rs.getString("status")));
        request.setHandledBy(rs.getString("handled_by"));
        request.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
        return request;
    }
}