package fintech.mail;

import fintech.mail.InfraiEmailClient.DomainVerification;
import fintech.mail.PaymentNotificationService.PaymentEvent;
import fintech.mail.PaymentNotificationService.PaymentState;
import fintech.mail.PaymentNotificationService.RiskLevel;

public final class FintechMailExample {
    public static void main(String[] args) {
        if (args.length != 3) {
            throw new IllegalArgumentException("Usage: <sending-domain> <from-address> <customer-email>");
        }
        InfraiEmailClient client = new InfraiEmailClient(ServiceConfig.fromEnvironment());
        DomainVerification verification = client.verifyDomain(args[0], "domain-" + args[0]);
        System.out.println("Domain " + verification.domain() + " verification: " + verification.status());

        PaymentNotificationService service = new PaymentNotificationService((to, subject, html, requestId) ->
                client.sendEmail(to, subject, html, args[1], requestId).messageId());
        PaymentEvent event = new PaymentEvent("pay_course_1042", args[2], 12900, "usd",
                PaymentState.SETTLED, RiskLevel.ELEVATED);
        PaymentNotificationService.Decision decision = service.handle(event);
        System.out.println(decision.auditNote() + "; message_id=" + decision.messageId());
    }
}
