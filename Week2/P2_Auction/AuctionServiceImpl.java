
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class AuctionServiceImpl extends UnicastRemoteObject
        implements AuctionService {

    private final LamportClock clock =
            new LamportClock("AUCTION_SERVER");

    private final Map<String, AuctionClientCallback> bidders =
            new LinkedHashMap<>();

    private final List<Event> eventLog =
            new ArrayList<>();

    private double highestBid = 20000.0;
    private String highestBidder = "NONE";
    private int highestBidTimestamp = 0;

    private final String itemName = "Laptop";

    private boolean auctionActive = true;

    public AuctionServiceImpl() throws RemoteException {
        super();

        clock.tick();
        logEvent("Auction Initialized: " + itemName);
    }

    private void logEvent(String description) {
        Event event = new Event(
                clock.getProcessId(),
                description,
                clock.getClock()
        );

        eventLog.add(event);
        System.out.println(event);
    }

    @Override
    public synchronized void joinAuction(
            String bidderId,
            AuctionClientCallback callback,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);

        if (!auctionActive) {
            throw new RemoteException("Auction has ended.");
        }

        if (bidders.containsKey(bidderId)) {
            throw new RemoteException("Bidder already registered.");
        }

        bidders.put(bidderId, callback);

        clock.tick();
        logEvent("Bidder Joined: " + bidderId);

        System.out.println(
                bidderId + " joined the auction."
        );
    }

    @Override
    public Message placeBid(Message bid)
            throws RemoteException {

        String bidderId = bid.getSenderId();
        double amount;

        List<AuctionClientCallback> callbacks;
        Message acknowledgement;
        Message update = null;

        synchronized (this) {

            clock.receiveEvent(bid.getTimestamp());

            if (!bidders.containsKey(bidderId)) {
                throw new RemoteException("Bidder not registered.");
            }

            if (!auctionActive) {
                throw new RemoteException("Auction has ended.");
            }

            try {
                amount = Double.parseDouble(
                        bid.getContent().trim()
                );

                if (!Double.isFinite(amount) || amount <= 0) {
                    throw new NumberFormatException();
                }

            } catch (NumberFormatException e) {

                clock.tick();
                logEvent("Invalid Bid Format: " + bidderId);

                return new Message(
                        "AUCTION_SERVER",
                        "REJECTED|Invalid bid amount",
                        clock.sendEvent()
                );
            }

            clock.tick();
            logEvent("Bid Received: " + bidderId
                    + " = " + amount + " (clientTs=" + bid.getTimestamp() + ")");

            boolean wonTieBreaker = false;
            if (amount < highestBid || (amount == highestBid && highestBidder.equals("NONE"))) {

                clock.tick();
                logEvent("Bid Rejected: " + bidderId);

                return new Message(
                        "AUCTION_SERVER",
                        "REJECTED|Bid must exceed current highest bid",
                        clock.sendEvent()
                );
            } else if (amount == highestBid) {
                // Deterministic tie-breaking: earlier Lamport timestamp wins;
                // if timestamps are equal, lexicographically smaller bidderId wins.
                int bidTs = bid.getTimestamp();
                boolean newWins = (bidTs < highestBidTimestamp)
                        || (bidTs == highestBidTimestamp
                        && bidderId.compareTo(highestBidder) < 0);

                clock.tick();
                logEvent("Tie-Breaker Evaluated: " + bidderId + " (ts=" + bidTs + ") vs "
                        + highestBidder + " (ts=" + highestBidTimestamp + ")");

                if (!newWins) {
                    clock.tick();
                    logEvent("Bid Rejected (Tie-Breaker Lost): " + bidderId);

                    return new Message(
                            "AUCTION_SERVER",
                            "REJECTED|Tie-breaker lost to " + highestBidder
                                    + " (ts=" + highestBidTimestamp + ")",
                            clock.sendEvent()
                    );
                }
                wonTieBreaker = true;
            }

            highestBid = amount;
            highestBidder = bidderId;
            highestBidTimestamp = bid.getTimestamp();

            clock.tick();
            logEvent("Highest Bid Updated: " + bidderId
                    + " = " + highestBid);

            String content = bidderId + "|" + highestBid;

            callbacks = new ArrayList<>(bidders.values());

            update = new Message(
                    "AUCTION_SERVER",
                    content,
                    clock.sendEvent()
            );

            logEvent("Bid Update Broadcast Prepared");

            String ackText = wonTieBreaker
                    ? "ACCEPTED|Won tie-breaker! Your bid is now the highest bid"
                    : "ACCEPTED|Your bid is now the highest bid";

            acknowledgement = new Message(
                    "AUCTION_SERVER",
                    ackText,
                    clock.sendEvent()
            );
        }

        // Notify bidders outside the synchronized block.
        for (AuctionClientCallback callback : callbacks) {
            try {
                callback.receiveBidUpdate(update);
            } catch (RemoteException e) {
                System.out.println(
                        "Unable to notify one bidder."
                );
            }
        }

        return acknowledgement;
    }

    @Override
    public synchronized Message getAuctionStatus(
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);

        clock.tick();
        logEvent("Auction Status Requested");

        String content = itemName + "|"
                + highestBid + "|"
                + highestBidder + "|"
                + auctionActive;

        return new Message(
                "AUCTION_SERVER",
                content,
                clock.sendEvent()
        );
    }

    @Override
    public Message endAuction(
            int timestamp) throws RemoteException {

        List<AuctionClientCallback> callbacks;
        Message resultMessage;

        synchronized (this) {
            clock.receiveEvent(timestamp);

            if (!auctionActive) {
                return new Message(
                        "AUCTION_SERVER",
                        "Auction already ended",
                        clock.sendEvent()
                );
            }

            auctionActive = false;

            clock.tick();
            logEvent("Auction Ended");

            String result;

            if (highestBidder.equals("NONE")) {
                result = "No winner";
            } else {
                result = "Winner: " + highestBidder
                        + " | Winning Bid: " + highestBid;
            }

            clock.tick();
            logEvent(result);

            callbacks = new ArrayList<>(bidders.values());
            resultMessage = new Message(
                    "AUCTION_SERVER",
                    result,
                    clock.sendEvent()
            );
        }

        // Notify all connected bidders of the final auction result.
        for (AuctionClientCallback callback : callbacks) {
            try {
                callback.receiveAuctionResult(resultMessage);
            } catch (RemoteException e) {
                System.out.println("Unable to notify one bidder of auction result.");
            }
        }

        return resultMessage;
    }

    @Override
    public synchronized List<Event> getServerEventLog() throws RemoteException {

        List<Event> copy = new ArrayList<>(eventLog);

        copy.sort(
                Comparator.comparingInt(Event::getTimestamp)
                        .thenComparing(Event::getProcessId)
        );

        return copy;
    }
}
