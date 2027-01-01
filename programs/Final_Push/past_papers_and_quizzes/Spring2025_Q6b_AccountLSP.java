// Spring 2025 - Q6(b): Account & SavingAccount LSP Fix
class Account {
    protected double balance;

    public void deposit(double amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be greater than 0");
        }
        balance += amount;
    }

    public double getBalance() {
        return balance;
    }
}

class SavingAccount extends Account {
    private static final double MIN_BALANCE = 100.0;

    public boolean hasMinimumBalance() {
        return balance >= MIN_BALANCE;
    }
}

public class Spring2025_Q6b_AccountLSP {
    public static void main(String[] args) {
        Account acc = new SavingAccount();
        acc.deposit(50); // Honest contract: balance actually increases by 50
        System.out.println("Balance after depositing 50: " + acc.getBalance());

        SavingAccount saving = (SavingAccount) acc;
        System.out.println("Meets min balance (100)? " + saving.hasMinimumBalance());
    }
}
