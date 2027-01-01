// Spring 2025 - Q5: Welcome Book Point Online Bookstore (Polymorphic PrintBookInfo & PrintInvoice)
import java.util.ArrayList;
import java.util.List;

abstract class Book {
    protected String title;
    protected String description;
    protected double price;

    public Book(String title, String description, double price) {
        this.title = title;
        this.description = description;
        this.price = price;
    }

    public abstract void PrintBookInfo();

    public double getPrice() {
        return price;
    }
}

class ScienceBook extends Book {
    private String field;

    public ScienceBook(String title, String description, double price, String field) {
        super(title, description, price);
        this.field = field;
    }

    @Override
    public void PrintBookInfo() {
        System.out.println("[Science - " + field + "] " + title + " | " + description + " | Price: " + price);
    }
}

class ArtsBook extends Book {
    private String artType;

    public ArtsBook(String title, String description, double price, String artType) {
        super(title, description, price);
        this.artType = artType;
    }

    @Override
    public void PrintBookInfo() {
        System.out.println("[Arts - " + artType + "] " + title + " | " + description + " | Price: " + price);
    }
}

class CreativityBook extends Book {
    private String skillLevel;

    public CreativityBook(String title, String description, double price, String skillLevel) {
        super(title, description, price);
        this.skillLevel = skillLevel;
    }

    @Override
    public void PrintBookInfo() {
        System.out.println("[Creativity - " + skillLevel + "] " + title + " | " + description + " | Price: " + price);
    }
}

interface BookPayment {
    void pay(double amount);
}

class CreditCardBookPayment implements BookPayment {
    private String cardNumber;

    public CreditCardBookPayment(String cardNumber) {
        this.cardNumber = cardNumber;
    }

    @Override
    public void pay(double amount) {
        System.out.println("Paid " + amount + " via Credit Card (" + cardNumber + ")");
    }
}

class CODBookPayment implements BookPayment {
    private String address;

    public CODBookPayment(String address) {
        this.address = address;
    }

    @Override
    public void pay(double amount) {
        System.out.println("Cash on Delivery scheduled for " + amount + " at " + address);
    }
}

class Warehouse {
    public void requestBooks(List<Book> books) {
        System.out.println("Warehouse requested " + books.size() + " book(s).");
    }
}

class Delivery {
    public void requestDelivery(String address, String token) {
        System.out.println("Delivery requested to " + address + " [Token: " + token + "]");
    }
}

class HelpDesk {
    public void receiveInquiry(String email, String query) {
        System.out.println("Help Desk inquiry from " + email + ": " + query);
    }
}

class Customer {
    private String customerId;
    private String name;
    private String email;
    private String password;

    public Customer(String customerId, String name, String email, String password) {
        this.customerId = customerId;
        this.name = name;
        this.email = email;
        this.password = password;
    }

    public boolean verifyCredentials(String email, String password) {
        return this.email.equals(email) && this.password.equals(password);
    }

    public void writeHelpDesk(HelpDesk desk, String query) {
        desk.receiveInquiry(this.email, query);
    }
}

class BookOrder {
    private String tokenNumber;
    private String orderDate;
    private String status;
    private List<Book> books = new ArrayList<>();
    private BookPayment payment;

    public BookOrder(String tokenNumber, String orderDate, BookPayment payment) {
        this.tokenNumber = tokenNumber;
        this.orderDate = orderDate;
        this.payment = payment;
        this.status = "Pending";
    }

    public void addBook(Book b) {
        books.add(b);
    }

    public double calculateTotal() {
        double total = 0;
        for (Book b : books) {
            total += b.getPrice();
        }
        return total;
    }

    public void confirmOrder(Warehouse w, Delivery d, String address) {
        double total = calculateTotal();
        payment.pay(total);
        w.requestBooks(books);
        d.requestDelivery(address, tokenNumber);
        status = "Confirmed";
        System.out.println("Confirmation email sent. Token: " + tokenNumber);
    }

    public void PrintInvoice() {
        System.out.println("--- INVOICE ---");
        System.out.println("Token: " + tokenNumber + " | Date: " + orderDate);
        System.out.println("Books Ordered: " + books.size() + " | Total Cost: " + calculateTotal());
    }

    public String getStatus() {
        return status;
    }
}

public class Spring2025_Q5_WelcomeBookPoint {
    public static void main(String[] args) {
        Customer c = new Customer("C1", "Ayesha", "ayesha@nu.edu.pk", "pass123");
        if (!c.verifyCredentials("ayesha@nu.edu.pk", "pass123")) return;

        Book b1 = new ScienceBook("Brief History", "Physics basics", 1200, "Physics");
        Book b2 = new ArtsBook("Modern Art", "Painting guide", 900, "Painting");
        Book b3 = new CreativityBook("Think Big", "Design thinking", 1500, "Intermediate");

        for (Book b : new Book[]{b1, b2, b3}) {
            b.PrintBookInfo();
        }

        BookOrder order = new BookOrder("TK-101", "2025-05-29", new CreditCardBookPayment("4111-XXXX"));
        order.addBook(b1);
        order.addBook(b2);
        order.addBook(b3);
        order.confirmOrder(new Warehouse(), new Delivery(), "Hayatabad, Peshawar");
        order.PrintInvoice();
    }
}
