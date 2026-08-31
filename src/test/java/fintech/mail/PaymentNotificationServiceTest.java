package fintech.mail;

import fintech.mail.PaymentNotificationService.Action;
import fintech.mail.PaymentNotificationService.PaymentEvent;
import fintech.mail.PaymentNotificationService.PaymentState;
import fintech.mail.PaymentNotificationService.RiskLevel;

public final class PaymentNotificationServiceTest {
    public static void main(String[] args) {
        int[] sends = {0};
        PaymentNotificationService service = new PaymentNotificationService((to, subject, html, key) -> {
            sends[0]++;
            return "msg_test_42";
        });

        var highRisk = service.handle(new PaymentEvent("pay_7", "learner@example.com", 4900,
                "usd", PaymentState.SETTLED, RiskLevel.HIGH));
        require(highRisk.action() == Action.REQUIRE_REVIEW, "high-risk payment must enter review");
        require(highRisk.messageId() == null, "reviewed payment must not send a customer message");
        require(sends[0] == 0, "notification port must stay untouched during review");

        var normal = service.handle(new PaymentEvent("pay_8", "learner@example.com", 4900,
                "usd", PaymentState.SETTLED, RiskLevel.LOW));
        require(normal.action() == Action.NOTIFY_CUSTOMER, "low-risk payment must notify the customer");
        require("msg_test_42".equals(normal.messageId()), "audit result must retain message_id");
        require(sends[0] == 1, "exactly one notification must be sent");
        System.out.println("PASS: risk decision and notification boundary");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
