// Design Pattern: Chain of Responsibility (Behavioral)
// Slide Reference: Lecture 13-14 (Leave Processing)
abstract class LeaveHandler {
    protected LeaveHandler nextHandler;

    public void setNext(LeaveHandler nextHandler) {
        this.nextHandler = nextHandler;
    }

    public abstract void approveLeave(int days);
}

class TeamLead extends LeaveHandler {
    @Override
    public void approveLeave(int days) {
        if (days <= 3) {
            System.out.println("Team Lead approved " + days + " day(s) leave.");
        } else if (nextHandler != null) {
            nextHandler.approveLeave(days);
        }
    }
}

class ProjectManager extends LeaveHandler {
    @Override
    public void approveLeave(int days) {
        if (days <= 7) {
            System.out.println("Project Manager approved " + days + " day(s) leave.");
        } else if (nextHandler != null) {
            nextHandler.approveLeave(days);
        }
    }
}

class HRDirector extends LeaveHandler {
    @Override
    public void approveLeave(int days) {
        System.out.println("HR Director approved " + days + " day(s) leave.");
    }
}

public class ChainLeaveApproval {
    public static void main(String[] args) {
        LeaveHandler lead = new TeamLead();
        LeaveHandler pm = new ProjectManager();
        LeaveHandler hr = new HRDirector();

        lead.setNext(pm);
        pm.setNext(hr);

        lead.approveLeave(2);
        lead.approveLeave(5);
        lead.approveLeave(12);
    }
}
