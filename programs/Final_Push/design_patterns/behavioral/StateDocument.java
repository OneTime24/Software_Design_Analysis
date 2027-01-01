// Design Pattern: State (Behavioral)
// Slide Reference: Lecture 13-14 (Document Lifecycle)
interface DocumentState {
    void publish(Document doc);
}

class DraftState implements DocumentState {
    @Override
    public void publish(Document doc) {
        System.out.println("Draft sent to Moderation.");
        doc.setState(new ModerationState());
    }
}

class ModerationState implements DocumentState {
    @Override
    public void publish(Document doc) {
        System.out.println("Approved and Published!");
        doc.setState(new PublishedState());
    }
}

class PublishedState implements DocumentState {
    @Override
    public void publish(Document doc) {
        System.out.println("Already published. No further transition.");
    }
}

class Document {
    private DocumentState currentState = new DraftState();

    public void setState(DocumentState state) {
        this.currentState = state;
    }

    public void publish() {
        currentState.publish(this);
    }
}

public class StateDocument {
    public static void main(String[] args) {
        Document doc = new Document();
        doc.publish(); // Draft -> Moderation
        doc.publish(); // Moderation -> Published
        doc.publish(); // Already published
    }
}
