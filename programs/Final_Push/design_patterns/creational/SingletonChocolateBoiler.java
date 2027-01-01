// Design Pattern: Singleton (Creational) - Lazy Initialization
// Slide Reference: Lecture 13-14 (ChocolateBoiler)
public class SingletonChocolateBoiler {
    private boolean empty;
    private boolean boiled;
    private static SingletonChocolateBoiler uniqueInstance;

    private SingletonChocolateBoiler() {
        empty = true;
        boiled = false;
    }

    public static SingletonChocolateBoiler getInstance() {
        if (uniqueInstance == null) {
            uniqueInstance = new SingletonChocolateBoiler();
        }
        return uniqueInstance;
    }

    public void fill() {
        if (empty) {
            empty = false;
            boiled = false;
            System.out.println("Boiler filled with milk and chocolate.");
        }
    }

    public void boil() {
        if (!empty && !boiled) {
            boiled = true;
            System.out.println("Boiler contents boiled.");
        }
    }

    public void drain() {
        if (!empty && boiled) {
            empty = true;
            System.out.println("Boiler drained.");
        }
    }

    public static void main(String[] args) {
        SingletonChocolateBoiler b1 = SingletonChocolateBoiler.getInstance();
        SingletonChocolateBoiler b2 = SingletonChocolateBoiler.getInstance();

        System.out.println("Same instance? " + (b1 == b2));
        b1.fill();
        b2.boil();
        b1.drain();
    }
}
