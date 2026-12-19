public class LamportClock {
    private int clock;
    private final String processId;

    public LamportClock(String processId) {
        this.processId = processId;
        this.clock = 0;
    }

    // Rule 1: Internal event
    public synchronized int tick() {
        clock++;
        return clock;
    }

    // Rule 2: Send event
    public synchronized int sendEvent() {
        clock++;
        System.out.println(processId + " Send Event, Clock: " + clock);
        return clock;
    }

    // Rule 3: Receive event
    public synchronized int receiveEvent(int receivedTimestamp) {
        clock = Math.max(clock, receivedTimestamp) + 1;
        System.out.println(
            processId + " Receive Event, Received Timestamp: "
            + receivedTimestamp + ", Clock: " + clock
        );
        return clock;
    }

    public synchronized int getClock() {
        return clock;
    }

    public String getProcessId() {
        return processId;
    }
}
