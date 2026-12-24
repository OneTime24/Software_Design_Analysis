package case_study1;


public class BasePlusCommissionEmployee extends CommissionEmployee {

    private double baseSalary;

    public BasePlusCommissionEmployee(String name, int id,
                                      double sales, double rate,
                                      double baseSalary) {

        super(name, id, sales, rate);
        this.baseSalary = baseSalary;
    }

    @Override
    public double calculatePayment() {
        return baseSalary + super.calculatePayment();
    }
}
