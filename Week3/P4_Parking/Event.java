import java.io.Serializable;

public class Event implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String processId;
    private final String description;
    private final int timestamp;

    public Event(String processId, String description, int timestamp) {
        this.processId = processId;
        this.description = description;
        this.timestamp = timestamp;
    }

    public String getProcessId() {
        return processId;
    }

    public String getDescription() {
        return description;
    }

    public int getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return String.format(
            "%-14s %-56s %d",
            processId,
            description,
            timestamp
        );
    }
}
