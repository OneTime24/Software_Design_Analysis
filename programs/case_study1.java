


public abstract class Employee implements Payable {

    protected String name;
    protected int id;

    public Employee(String name, int id) {
        this.name = name;
        this.id = id;
    }

    public void displayDetails() {
        System.out.println("Name: " + name);
        System.out.println("ID: " + id);
    }
}


public class SalariedEmployee extends Employee {

    private double monthlySalary;

    public SalariedEmployee(String name, int id, double salary) {
        super(name, id);
        this.monthlySalary = salary;
    }

    @Override
    public double calculatePayment() {
        return monthlySalary;
    }
}


public class case_study1 {
    
}

