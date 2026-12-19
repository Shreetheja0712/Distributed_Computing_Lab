public class LamportClock {
    private int clock;
    private final String processId;

    public LamportClock(String processId) {
        this.processId = processId;
        this.clock = 0;
    }

    public synchronized int tick() {
        clock++;
        return clock;
    }

    public synchronized int sendEvent() {
        clock++;
        System.out.println(processId + " Send Event, Clock: " + clock);
        return clock;
    }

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
