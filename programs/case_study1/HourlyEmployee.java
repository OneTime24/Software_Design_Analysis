package case_study1;


public class HourlyEmployee extends Employee {

    private double hours;
    private double hourlyRate;

    public HourlyEmployee(String name, int id, double hours, double rate) {
        super(name, id);
        this.hours = hours;
        this.hourlyRate = rate;
    }

    @Override
    public double calculatePayment() {
        return hours * hourlyRate;
    }
}
