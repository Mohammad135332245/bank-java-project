package banque.model;

import java.math.BigDecimal;

public class AccountRequest extends Request {
    private final AccountType type;
    private final BigDecimal initialDeposit;

    public AccountRequest(long id, Client client, AccountType type, BigDecimal initialDeposit) {
        super(id, client);
        this.type = type;
        this.initialDeposit = initialDeposit;
    }

    public AccountType getType() {
        return type;
    }

    public BigDecimal getInitialDeposit() {
        return initialDeposit;
    }
}