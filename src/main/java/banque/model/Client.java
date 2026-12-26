package banque.model;

import java.math.BigDecimal;

public class Client {

    private long id;
    private String cin;
    private String fullName;
    private String login;
    private String passwordHash;
    private BigDecimal monthlySalary ;
    private int failedAttempts;

    public  Client(long id, String cin,  String fullName, String login, String passwordHash, BigDecimal monthlySalary, int failedAttempts) {
        this.id = id;
        this.cin = cin;
        this.fullName = fullName;
        this.login = login;
        this.passwordHash = passwordHash;
        this.monthlySalary = monthlySalary;
        this.failedAttempts = failedAttempts;
    }

    public long getId() {
        return id;
    }
    public void setId(long id) {
        this.id = id;
    }
    public String getCin() {
        return cin;
    }
    public void setCin(String cin) {
        this.cin = cin;
    }
    public String getFullName() {
        return fullName;
    }
    public void setFullName(String fullName) {
        this.fullName = fullName;
    }
    public String getLogin() {
        return login;
    }
    public void setLogin(String login) {
        this.login = login;
    }
    public String getPasswordHash() {
        return passwordHash;
    }
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
    public BigDecimal getMonthlySalary() {
        return monthlySalary;
    }
    public void setMonthlySalary(BigDecimal monthlySalary) {
        this.monthlySalary = monthlySalary;
    }
    public int getFailedAttempts() {
        return failedAttempts;
    }
    public void setFailedAttempts(int failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

}
