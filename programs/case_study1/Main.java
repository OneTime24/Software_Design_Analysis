package case_study1;


public class Main {

    public static void main(String[] args) {

        Employee[] employees = new Employee[4];

        employees[0] =
            new SalariedEmployee("Ali", 101, 50000);

        employees[1] =
            new HourlyEmployee("Ahmed", 102, 160, 300);

        employees[2] =
            new CommissionEmployee("Usman", 103, 100000, 0.10);

        employees[3] =
            new BasePlusCommissionEmployee(
                "Hamza", 104, 100000, 0.10, 20000
            );

        for (Employee e : employees) {

            e.displayDetails();

            System.out.println(
                "Payment: " + e.calculatePayment()
            );

            System.out.println("----------------");
        }
    }
}
