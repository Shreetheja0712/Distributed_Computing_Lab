import java.time.Clock;

public class LamportClock {
    private int clock;
    private final String processId;

    public LamportClock(String processId){
        this.processId = processId;
        this.clock = 0;
    }

    //rule 1
    public synchronized int tick(){
        clock++;
        return clock;
    }

    //rule 2
    public synchronized int sendEvent(){
        clock++;
        System.out.println(
            processId+"Send Event , ClocK:"+clock
        );
        return clock;
    }
    //rule 3
    public synchronized int receiveEvent(int receivedTimeStamp){
        clock = Math.max(clock, receivedTimeStamp)+1;

        System.out.println(
            processId+"Receive Event , received time stamp :"+receivedTimeStamp+" ,Clock:" +clock
        );
        return clock;
    }

    public synchronized int getClock(){
        return clock;
    }

    public String getProcessId(){
        return processId;
    }
    
}