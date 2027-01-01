package banque.simulation;

import banque.model.Account;
import banque.model.AccountType;
import banque.model.CurrentAccount;
import banque.model.JointAccount;
import banque.model.SavingsAccount;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// Statistics computed from a list of accounts, with streams.
public class BankStatistics {

    // Sum of all balances: reduce starts at 0 and adds the balances one by one
    public BigDecimal totalBalance(List<Account> a) {
        return a.stream()
                .map(Account::getBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // Number of accounts of each type (a type with no account is not in the map)
    public Map<AccountType, Long> countByType(List<Account> a) {
        return a.stream()
                .collect(Collectors.groupingBy(this::typeOf, Collectors.counting()));
    }

    // The n accounts with the biggest balances, biggest first
    public List<Account> topAccounts(List<Account> a, int n) {
        return a.stream()
                .sorted(Comparator.comparing(Account::getBalance).reversed())
                .limit(n)
                .toList();
    }

    // Account has no getType(): we find the type from the Java class
    private AccountType typeOf(Account account) {
        if (account instanceof SavingsAccount) {
            return AccountType.SAVINGS;
        }
        if (account instanceof JointAccount) {
            return AccountType.JOINT;
        }
        if (account instanceof CurrentAccount) {
            return AccountType.CURRENT;
        }
        throw new IllegalArgumentException("Type de compte inconnu");
    }
}