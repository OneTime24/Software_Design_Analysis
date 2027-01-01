// Design Pattern: Decorator (Structural) - Russian Doll Analogy
// Exam Reference: Spring 2026 Q5(D)
interface Coffee {
    double getCost();
    String getDescription();
}

class SimpleCoffee implements Coffee {
    @Override
    public double getCost() { return 100.0; }

    @Override
    public String getDescription() { return "Simple Coffee"; }
}

abstract class CoffeeDecorator implements Coffee {
    protected Coffee wrapped;

    public CoffeeDecorator(Coffee coffee) {
        this.wrapped = coffee;
    }
}

class MilkDecorator extends CoffeeDecorator {
    public MilkDecorator(Coffee coffee) { super(coffee); }

    @Override
    public double getCost() { return wrapped.getCost() + 30.0; }

    @Override
    public String getDescription() { return wrapped.getDescription() + ", Milk"; }
}

class SugarDecorator extends CoffeeDecorator {
    public SugarDecorator(Coffee coffee) { super(coffee); }

    @Override
    public double getCost() { return wrapped.getCost() + 10.0; }

    @Override
    public String getDescription() { return wrapped.getDescription() + ", Sugar"; }
}

public class DecoratorCoffee {
    public static void main(String[] args) {
        Coffee order = new SugarDecorator(new MilkDecorator(new SimpleCoffee()));
        System.out.println(order.getDescription() + " -> Cost: " + order.getCost());
    }
}
