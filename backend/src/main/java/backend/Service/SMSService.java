package backend.Service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

@Service
public class SMSService {
    
    private static final String NOTIFYLK_SEND_URL = "https://app.notify.lk/api/v1/send";
    private static final Logger logger = LoggerFactory.getLogger(SMSService.class);

    @Value("${notifylk.user-id:}")
    private String notifyUserId;
    
    @Value("${notifylk.api-key:}")
    private String notifyApiKey;
    
    @Value("${notifylk.sender-id:}")
    private String notifySenderId;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    /**
     * Send emergency blood request notification SMS to donor
     * @param donorPhone Donor's phone number
     * @param donorName Donor's name
     * @param bloodType Blood type needed
     * @param hospital Hospital name
     * @param city City/location
     * @param units Units needed
     * @param contactNumber Hospital contact number
     * @return true if SMS sent successfully
     */
    public boolean sendEmergencyNotificationSMS(String donorPhone, String donorName, 
                                                 String bloodType, String hospital, String city,
                                                 int units, String contactNumber) {
        try {
            String smsBody = String.format(
                "Hi %s, URGENT blood request: %d units of %s blood needed at %s, %s. You match this request. Contact: %s",
                donorName,
                units,
                bloodType,
                hospital,
                city,
                contactNumber
            );
            return sendSimpleSMS(donorPhone, smsBody);
            
        } catch (Exception e) {
            logger.error("Failed to send SMS to " + donorPhone + ": " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Send a generic SMS
     * @param phoneNumber Recipient phone number
     * @param message Message text
     * @return true if sent successfully
     */
    public boolean sendSimpleSMS(String phoneNumber, String message) {
        try {
            if (!isConfigured()) {
                logger.warn("Notify.lk SMS is not configured. Skipping SMS to: " + phoneNumber);
                return false;
            }
            if (isBlank(phoneNumber)) {
                logger.warn("Recipient phone number is empty. Skipping SMS.");
                return false;
            }
            
            String formattedPhone = formatPhoneNumber(phoneNumber);
            String body = buildRequestBody(formattedPhone, message);
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(NOTIFYLK_SEND_URL))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            boolean sent = response.statusCode() >= 200
                    && response.statusCode() < 300
                    && response.body() != null
                    && response.body().toLowerCase().contains("\"status\":\"success\"");
            
            if (sent) {
                logger.info("Notify.lk SMS sent successfully to: " + phoneNumber);
            } else {
                logger.warn("Notify.lk SMS failed for: " + phoneNumber
                        + " HTTP " + response.statusCode()
                        + " Response: " + response.body());
            }
            return sent;
            
        } catch (Exception e) {
            logger.error("Failed to send SMS to " + phoneNumber + ": " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Format phone number to Notify.lk format: 9471XXXXXXX
     * @param phoneNumber Phone number to format
     * @return Formatted phone number without +
     */
    private String formatPhoneNumber(String phoneNumber) {
        String cleaned = phoneNumber.replaceAll("[^0-9]", "");
        
        if (cleaned.startsWith("0")) {
            return "94" + cleaned.substring(1);
        }
        if (cleaned.startsWith("94")) {
            return cleaned;
        }
        
        return "94" + cleaned;
    }

    private String buildRequestBody(String phoneNumber, String message) {
        return "user_id=" + encode(notifyUserId)
                + "&api_key=" + encode(notifyApiKey)
                + "&sender_id=" + encode(notifySenderId)
                + "&to=" + encode(phoneNumber)
                + "&message=" + encode(message);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public boolean isConfigured() {
        return !isBlank(notifyUserId) && !isBlank(notifyApiKey) && !isBlank(notifySenderId);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
