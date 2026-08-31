package fintech.mail;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class InfraiEmailClient {
    private static final Pattern OK = Pattern.compile("\\\"ok\\\"\\s*:\\s*(true|false)");
    private static final Pattern CODE = Pattern.compile("\\\"code\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Pattern STATUS = Pattern.compile("\\\"verification\\\"\\s*:\\s*\\{[^}]*\\\"status\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Pattern MESSAGE_ID = Pattern.compile("\\\"message_id\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private final ServiceConfig config;
    private final HttpClient http;

    public InfraiEmailClient(ServiceConfig config) {
        this(config, HttpClient.newBuilder().connectTimeout(config.requestTimeout()).build());
    }

    InfraiEmailClient(ServiceConfig config, HttpClient http) {
        this.config = config;
        this.http = http;
    }

    public DomainVerification verifyDomain(String domain, String requestId) {
        String body = "{\"domain\":\"" + json(domain) + "\"}";
        Envelope envelope = post("/v1/email/domain/verify", body, requestId);
        return new DomainVerification(domain, required(STATUS, envelope.body(), "verification.status"));
    }

    public SendReceipt sendEmail(String to, String subject, String html, String from, String requestId) {
        String body = "{\"to\":\"" + json(to) + "\",\"subject\":\"" + json(subject)
                + "\",\"html\":\"" + json(html) + "\",\"from\":\"" + json(from) + "\"}";
        Envelope envelope = post("/v1/email/send", body, requestId);
        return new SendReceipt(required(MESSAGE_ID, envelope.body(), "message_id"));
    }

    private Envelope post(String path, String body, String requestId) {
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(config.baseUri().resolve(path))
                    .timeout(config.requestTimeout())
                    .header("Authorization", "Bearer " + config.apiKey())
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", requestId)
                    .method("POST", HttpRequest.BodyPublishers.ofString(body))
                    .build();
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                Envelope envelope = decode(response.statusCode(), response.body());
                if (response.statusCode() == 429 && attempt < 3) {
                    sleep(retryDelay(response, attempt));
                    continue;
                }
                if (!envelope.ok()) {
                    throw new InfraiException(envelope.errorCode(), response.statusCode());
                }
                if (response.statusCode() >= 500) {
                    throw new InfraiException("transport", response.statusCode());
                }
                return envelope;
            } catch (IOException e) {
                throw new IllegalStateException("Email request could not be completed", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Email request was interrupted", e);
            }
        }
        throw new IllegalStateException("Retry budget exhausted");
    }

    private static Envelope decode(int httpStatus, String body) {
        Matcher ok = OK.matcher(body);
        if (!ok.find()) {
            throw new InfraiException("invalid_envelope", httpStatus);
        }
        Matcher code = CODE.matcher(body);
        return new Envelope(Boolean.parseBoolean(ok.group(1)), code.find() ? code.group(1) : "request_rejected", body);
    }

    private static Duration retryDelay(HttpResponse<?> response, int attempt) {
        return response.headers().firstValue("Retry-After")
                .map(value -> {
                    try { return Duration.ofSeconds(Long.parseLong(value)); }
                    catch (NumberFormatException ignored) { return Duration.ofSeconds(1L << attempt); }
                })
                .orElse(Duration.ofSeconds(1L << attempt));
    }

    private static void sleep(Duration duration) throws InterruptedException {
        Thread.sleep(duration.toMillis());
    }

    private static String required(Pattern pattern, String body, String field) {
        Matcher matcher = pattern.matcher(body);
        if (!matcher.find()) throw new IllegalStateException("Successful response omitted " + field);
        return matcher.group(1);
    }

    private static String json(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    private record Envelope(boolean ok, String errorCode, String body) {}
    public record DomainVerification(String domain, String status) {}
    public record SendReceipt(String messageId) {}

    public static final class InfraiException extends RuntimeException {
        private final int httpStatus;
        InfraiException(String code, int httpStatus) {
            super(code);
            this.httpStatus = httpStatus;
        }
        public int httpStatus() { return httpStatus; }
    }
}
