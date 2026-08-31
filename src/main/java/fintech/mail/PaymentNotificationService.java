package fintech.mail;

import java.util.Locale;

public final class PaymentNotificationService {
    public enum PaymentState { SETTLED, DECLINED }
    public enum RiskLevel { LOW, ELEVATED, HIGH }
    public enum Action { NOTIFY_CUSTOMER, REQUIRE_REVIEW }

    public record PaymentEvent(String eventId, String customerEmail, long amountMinor,
                               String currency, PaymentState state, RiskLevel risk) {}
    public record Decision(Action action, String auditNote, String messageId) {}

    @FunctionalInterface
    public interface NotificationPort {
        String send(String to, String subject, String html, String requestId);
    }

    private final NotificationPort notifications;

    public PaymentNotificationService(NotificationPort notifications) {
        this.notifications = notifications;
    }

    public Decision handle(PaymentEvent event) {
        if (event.risk() == RiskLevel.HIGH) {
            return new Decision(Action.REQUIRE_REVIEW,
                    "payment=" + event.eventId() + "; risk=HIGH; notification=held", null);
        }
        String amount = event.currency().toUpperCase(Locale.ROOT) + " " + (event.amountMinor() / 100.0);
        String outcome = event.state() == PaymentState.SETTLED ? "Payment confirmed" : "Payment declined";
        String messageId = notifications.send(event.customerEmail(), outcome,
                "<p>" + outcome + "</p><p>Reference: " + event.eventId() + "</p><p>Amount: " + amount + "</p>",
                "payment-" + event.eventId());
        return new Decision(Action.NOTIFY_CUSTOMER,
                "payment=" + event.eventId() + "; risk=" + event.risk() + "; notification=sent", messageId);
    }
}
