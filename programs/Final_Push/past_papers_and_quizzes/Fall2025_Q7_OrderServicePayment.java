// Fall 2025 - Q7: OrderService Low Coupling (DIP + OCP)
interface PaymentMethod {
    void pay(double amount);
}

class CreditCardPayment implements PaymentMethod {
    @Override
    public void pay(double amount) {
        System.out.println("Paid " + amount + " using Credit Card");
    }
}

class DebitCardPayment implements PaymentMethod {
    @Override
    public void pay(double amount) {
        System.out.println("Paid " + amount + " using Debit Card");
    }
}

class PayPalPayment implements PaymentMethod {
    @Override
    public void pay(double amount) {
        System.out.println("Paid " + amount + " using PayPal");
    }
}

class OrderService {
    private PaymentMethod paymentMethod;

    public OrderService(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public void processOrder(double amount) {
        paymentMethod.pay(amount);
    }
}

public class Fall2025_Q7_OrderServicePayment {
    public static void main(String[] args) {
        OrderService s1 = new OrderService(new CreditCardPayment());
        s1.processOrder(5000);

        OrderService s2 = new OrderService(new PayPalPayment());
        s2.processOrder(2500);
    }
}
