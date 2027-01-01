// Quiz #05 - Q1: Interface Segregation Principle (ISP) Fix
interface OrderTaker {
    void takeOrder();
}

interface Cook {
    void cookFood();
}

interface DeliveryRider {
    void deliverOrder();
}

class Waiter implements OrderTaker {
    @Override
    public void takeOrder() {
        System.out.println("Waiter taking order.");
    }
}

class Chef implements Cook {
    @Override
    public void cookFood() {
        System.out.println("Chef cooking food.");
    }
}

class Rider implements DeliveryRider {
    @Override
    public void deliverOrder() {
        System.out.println("Rider delivering order.");
    }
}

public class Quiz5_Q1_RestaurantISP {
    public static void main(String[] args) {
        new Waiter().takeOrder();
        new Chef().cookFood();
        new Rider().deliverOrder();
    }
}
