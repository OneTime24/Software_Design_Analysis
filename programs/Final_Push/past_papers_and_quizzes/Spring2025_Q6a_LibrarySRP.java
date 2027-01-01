// Spring 2025 - Q6(a): Library Manager SRP Fix
import java.util.ArrayList;
import java.util.List;

class LibraryBook {
    private String title;

    public LibraryBook(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}

class LibraryManager {
    private List<LibraryBook> books = new ArrayList<>();

    public void addBook(LibraryBook b) {
        books.add(b);
    }

    public void deleteBook(LibraryBook b) {
        books.remove(b);
    }

    public LibraryBook searchBook(String title) {
        for (LibraryBook b : books) {
            if (b.getTitle().equalsIgnoreCase(title)) return b;
        }
        return null;
    }

    public List<LibraryBook> getBooks() {
        return books;
    }
}

class LibraryReportGenerator {
    public void generateReport(LibraryManager library) {
        System.out.println("Library Report - Total Books: " + library.getBooks().size());
        for (LibraryBook b : library.getBooks()) {
            System.out.println("- " + b.getTitle());
        }
    }
}

public class Spring2025_Q6a_LibrarySRP {
    public static void main(String[] args) {
        LibraryManager manager = new LibraryManager();
        manager.addBook(new LibraryBook("Design Patterns"));
        manager.addBook(new LibraryBook("Clean Code"));

        LibraryReportGenerator report = new LibraryReportGenerator();
        report.generateReport(manager);
    }
}
