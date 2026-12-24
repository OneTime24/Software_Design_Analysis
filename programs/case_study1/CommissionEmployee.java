package case_study1;

public class CommissionEmployee extends Employee {

    protected double grossSales;
    protected double commissionRate;

    public CommissionEmployee(String name, int id,
                              double sales, double rate) {
        super(name, id);
        this.grossSales = sales;
        this.commissionRate = rate;
    }

    @Override
    public double calculatePayment() {
        return grossSales * commissionRate;
    }
}
