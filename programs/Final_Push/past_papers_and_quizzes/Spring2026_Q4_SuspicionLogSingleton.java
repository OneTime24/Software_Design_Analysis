// Spring 2026 - Q4: SuspicionLog Lazy Singleton
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Spring2026_Q4_SuspicionLogSingleton {
    private static Spring2026_Q4_SuspicionLogSingleton instance = null;
    private List<String> flags;

    private Spring2026_Q4_SuspicionLogSingleton() {
        flags = new ArrayList<>();
    }

    public static Spring2026_Q4_SuspicionLogSingleton getInstance() {
        if (instance == null) {
            instance = new Spring2026_Q4_SuspicionLogSingleton();
        }
        return instance;
    }

    public void raiseFlag(String departmentName, String contractId, String suspicionReason) {
        String entry = LocalDateTime.now()
                + " | Dept: " + departmentName
                + " | Contract: " + contractId
                + " | Reason: " + suspicionReason;
        flags.add(entry);
    }

    public List<String> getAllFlags() {
        return new ArrayList<>(flags);
    }

    public void clearLog() {
        flags.clear();
    }

    public static void main(String[] args) {
        Spring2026_Q4_SuspicionLogSingleton financeLog = Spring2026_Q4_SuspicionLogSingleton.getInstance();
        financeLog.raiseFlag("Finance", "C-101", "Overpricing");

        Spring2026_Q4_SuspicionLogSingleton auditLog = Spring2026_Q4_SuspicionLogSingleton.getInstance();
        auditLog.raiseFlag("Audit", "C-205", "Missing documentation");

        System.out.println("Same instance: " + (financeLog == auditLog));
        for (String flag : auditLog.getAllFlags()) {
            System.out.println(flag);
        }

        auditLog.clearLog();
    }
}
