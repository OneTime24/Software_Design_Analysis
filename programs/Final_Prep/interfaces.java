
package Final_Prep;

// 1. Interface
interface Payable {
    double getPayment();
}


// 2. Invoice implements Payable

class Invoice implements Payable {

    private double price;
    private int quantity;

    Invoice(double price, int quantity) {
        this.price = price;
        
        this.quantity = quantity;
    }

    @Override
    public double getPayment() {
        return price * quantity;
    }
}


// 3. Abstract Employee class implements Payable
abstract class Employee implements Payable {

    protected String name;

    public Employee(String name) {
        this.name = name;
    }

    public abstract double getEarnings();

    @Override
    public double getPayment() {
        return getEarnings();
    }
}


// 4. Full-time Employee
class FullTimeEmployee extends Employee {

    private double salary;

    FullTimeEmployee(String name, double salary) {
        super(name);
        this.salary = salary;
    }

    @Override
    public double getEarnings() {
        return salary;
    }
}


// 5. Part-time Employee
class PartTimeEmployee extends Employee {

    private double hourlyRate;
    private int hoursWorked;

    PartTimeEmployee(String name, double hourlyRate, int hoursWorked) {
        super(name);
        this.hourlyRate = hourlyRate;
        this.hoursWorked = hoursWorked;
    }

    @Override
    public double getEarnings() {
        return hourlyRate * hoursWorked;
    }
}


// 6. Main class
public class interfaces {

    public static void main(String[] args) {

        Payable[] payments = {

            new Invoice(500, 3),

            new FullTimeEmployee("Ali", 80000),

            new PartTimeEmployee("Ahmed", 1000, 40)

        };

        for (Payable p : payments) {

            System.out.println("Payment: " + p.getPayment());

        }
    }
}
