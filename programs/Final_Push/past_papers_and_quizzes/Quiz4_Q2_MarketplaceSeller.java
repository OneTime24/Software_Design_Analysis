// Quiz #04 - Q2: Online Marketplace Seller Fee (Abstract Class & Polymorphism)
abstract class Seller {
    protected String name;

    public Seller(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public abstract double calculateFee();
}

class PerOrderSeller extends Seller {
    private int orders;
    private double feePerOrder;

    public PerOrderSeller(String name, int orders, double feePerOrder) {
        super(name);
        this.orders = orders;
        this.feePerOrder = feePerOrder;
    }

    @Override
    public double calculateFee() {
        if (orders <= 100) {
            return orders * feePerOrder;
        }
        int extraOrders = orders - 100;
        return (100 * feePerOrder) + (extraOrders * feePerOrder * 0.5);
    }
}

class CommissionSeller extends Seller {
    private double monthlySales;
    private double commissionRate; // e.g., 10 for 10%

    public CommissionSeller(String name, double monthlySales, double commissionRate) {
        super(name);
        this.monthlySales = monthlySales;
        this.commissionRate = commissionRate;
    }

    @Override
    public double calculateFee() {
        double baseFee = monthlySales * (commissionRate / 100.0);
        return baseFee * 0.90; // 10% discount this month
    }
}

public class Quiz4_Q2_MarketplaceSeller {
    public static void main(String[] args) {
        Seller[] sellers = {
            new PerOrderSeller("TechZone", 80, 100),
            new PerOrderSeller("GadgetHub", 120, 100),
            new CommissionSeller("StyleMart", 100000, 10)
        };

        for (Seller s : sellers) {
            System.out.println(s.getName() + " monthly fee: " + s.calculateFee());
        }
    }
}
