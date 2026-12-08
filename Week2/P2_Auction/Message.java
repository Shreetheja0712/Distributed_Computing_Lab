
import java.io.Serializable;

public class Message implements Serializable {

    private static final long serialVersionUID = 1L;

    private String senderId;
    private String content;
    private int timestamp;

    public Message(String senderId,
                   String content,
                   int timestamp) {

        this.senderId = senderId;
        this.content = content;
        this.timestamp = timestamp;
    }

    public String getSenderId() {
        return senderId;
    }

    public String getContent() {
        return content;
    }

    public int getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {

        return "Sender: " + senderId
             + " | Content: " + content
             + " | Timestamp: " + timestamp;
    }
}
