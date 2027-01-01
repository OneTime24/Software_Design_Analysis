// Fall 2025 - Q5: Bank Loan Approval (Chain of Responsibility in Java)
abstract class LoanApprover {
    protected LoanApprover nextApprover;

    public void setNextApprover(LoanApprover nextApprover) {
        this.nextApprover = nextApprover;
    }

    public abstract void approveLoan(double amount);
}

class LoanOfficer extends LoanApprover {
    @Override
    public void approveLoan(double amount) {
        if (amount <= 0) {
            System.out.println("Invalid loan amount: $" + amount);
        } else if (amount <= 10000) {
            System.out.println("Loan Officer approved loan of $" + amount);
        } else if (nextApprover != null) {
            System.out.println("Loan Officer forwarded $" + amount);
            nextApprover.approveLoan(amount);
        }
    }
}

class BranchManager extends LoanApprover {
    @Override
    public void approveLoan(double amount) {
        if (amount <= 50000) {
            System.out.println("Branch Manager approved loan of $" + amount);
        } else if (nextApprover != null) {
            System.out.println("Branch Manager forwarded $" + amount);
            nextApprover.approveLoan(amount);
        }
    }
}

class RegionalDirector extends LoanApprover {
    @Override
    public void approveLoan(double amount) {
        if (amount > 50000) {
            System.out.println("Regional Director approved loan of $" + amount);
        } else if (nextApprover != null) {
            nextApprover.approveLoan(amount);
        }
    }
}

public class Fall2025_Q5_BankLoanChain {
    public static void main(String[] args) {
        LoanApprover officer = new LoanOfficer();
        LoanApprover manager = new BranchManager();
        LoanApprover director = new RegionalDirector();

        officer.setNextApprover(manager);
        manager.setNextApprover(director);

        officer.approveLoan(8000);
        officer.approveLoan(30000);
        officer.approveLoan(120000);
    }
}
