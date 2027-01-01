// Spring 2026 - Q3: Vehicle Range Calculation (Polymorphism / OCP)
abstract class RangeVehicle {
    public abstract double calculateRange();
}

class RangeCar extends RangeVehicle {
    private double fuelCapacity;

    public RangeCar(double fuelCapacity) {
        this.fuelCapacity = fuelCapacity;
    }

    @Override
    public double calculateRange() {
        return fuelCapacity * 15;
    }
}

class RangeTruck extends RangeVehicle {
    private double fuelCapacity;

    public RangeTruck(double fuelCapacity) {
        this.fuelCapacity = fuelCapacity;
    }

    @Override
    public double calculateRange() {
        return fuelCapacity * 8;
    }
}

class ElectricCar extends RangeVehicle {
    private double batteryKWh;
    private double kmPerKWh;

    public ElectricCar(double batteryKWh, double kmPerKWh) {
        this.batteryKWh = batteryKWh;
        this.kmPerKWh = kmPerKWh;
    }

    @Override
    public double calculateRange() {
        return batteryKWh * kmPerKWh;
    }
}

class HybridTruck extends RangeVehicle {
    private double fuelCapacity;
    private double batteryKWh;

    public HybridTruck(double fuelCapacity, double batteryKWh) {
        this.fuelCapacity = fuelCapacity;
        this.batteryKWh = batteryKWh;
    }

    @Override
    public double calculateRange() {
        return (fuelCapacity * 10) + (batteryKWh * 3);
    }
}

public class Spring2026_Q3_VehicleRange {
    public static void main(String[] args) {
        RangeVehicle[] vehicles = {
            new RangeCar(40),
            new RangeTruck(100),
            new ElectricCar(60, 6),
            new HybridTruck(50, 20)
        };

        for (RangeVehicle v : vehicles) {
            System.out.println("Range: " + v.calculateRange() + " km");
        }
    }
}
