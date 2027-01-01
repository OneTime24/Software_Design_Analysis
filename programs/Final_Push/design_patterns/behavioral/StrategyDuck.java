// Design Pattern: Strategy (Behavioral)
// Slide Reference: Lecture 13-14 (Duck Simulator)
interface FlyBehavior {
    void fly();
}

class FlyWithWings implements FlyBehavior {
    @Override
    public void fly() { System.out.println("Flying with wings!"); }
}

class FlyNoWay implements FlyBehavior {
    @Override
    public void fly() { System.out.println("I cannot fly."); }
}

class FlyRocketPowered implements FlyBehavior {
    @Override
    public void fly() { System.out.println("Flying with a rocket!"); }
}

abstract class Duck {
    protected FlyBehavior flyBehavior;

    public void setFlyBehavior(FlyBehavior fb) {
        this.flyBehavior = fb;
    }

    public void performFly() {
        flyBehavior.fly();
    }
}

class MallardDuck extends Duck {
    public MallardDuck() {
        flyBehavior = new FlyWithWings();
    }
}

class RubberDuck extends Duck {
    public RubberDuck() {
        flyBehavior = new FlyNoWay();
    }
}

public class StrategyDuck {
    public static void main(String[] args) {
        Duck mallard = new MallardDuck();
        mallard.performFly();

        Duck rubber = new RubberDuck();
        rubber.performFly();

        // Runtime swap using Strategy
        rubber.setFlyBehavior(new FlyRocketPowered());
        rubber.performFly();
    }
}
