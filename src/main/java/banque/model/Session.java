package banque.model;

import java.util.List;

public record Session(Client client, List<Long> accountIds) {
    public Session {
        accountIds = List.copyOf(accountIds);
    }
}