// Quiz #05 - Q2: Low-Coupling ReminderService (SRP + OCP + DIP)
interface ReminderSender {
    void send(String message);
}

class SmsSender implements ReminderSender {
    @Override
    public void send(String message) {
        System.out.println("SMS: " + message);
    }
}

class EmailSender implements ReminderSender {
    @Override
    public void send(String message) {
        System.out.println("Email: " + message);
    }
}

class WhatsAppSender implements ReminderSender {
    @Override
    public void send(String message) {
        System.out.println("WhatsApp: " + message);
    }
}

interface ReminderLogger {
    void saveLog(String message);
}

class FileLogger implements ReminderLogger {
    @Override
    public void saveLog(String message) {
        System.out.println("Log saved to file: " + message);
    }
}

class DatabaseLogger implements ReminderLogger {
    @Override
    public void saveLog(String message) {
        System.out.println("Log saved to database: " + message);
    }
}

class ReminderService {
    private ReminderSender sender;
    private ReminderLogger logger;

    public ReminderService(ReminderSender sender, ReminderLogger logger) {
        this.sender = sender;
        this.logger = logger;
    }

    public void sendReminder(String message) {
        sender.send(message);
        logger.saveLog(message);
    }
}

public class Quiz5_Q2_ReminderServiceSOLID {
    public static void main(String[] args) {
        ReminderService s1 = new ReminderService(new SmsSender(), new FileLogger());
        s1.sendReminder("Appointment at 10:00 AM");

        ReminderService s2 = new ReminderService(new WhatsAppSender(), new DatabaseLogger());
        s2.sendReminder("Appointment at 2:00 PM");
    }
}
