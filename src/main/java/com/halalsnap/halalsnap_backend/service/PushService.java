package com.halalsnap.halalsnap_backend.service;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.DeviceToken;
import com.halalsnap.halalsnap_backend.repository.DeviceTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private final DeviceTokenRepository deviceTokenRepository;

    public PushService(DeviceTokenRepository deviceTokenRepository) {
        this.deviceTokenRepository = deviceTokenRepository;
    }

    /**
     * Sends a push to every device registered to this user.
     * data is extra key/value info for the app (e.g. productId so a tap opens the product).
     */
    public void sendToUser(AppUser user, String title, String body, Map<String, String> data) {
        if (FirebaseApp.getApps().isEmpty()) {
            return; // Firebase not configured; push disabled
        }

        List<DeviceToken> tokens = deviceTokenRepository.findByUser(user);
        for (DeviceToken deviceToken : tokens) {
            Message message = Message.builder()
                    .setFid(deviceToken.getFid())
                    .setNotification(Notification.builder()
                            .setTitle(title)
                            .setBody(body)
                            .build())
                    .putAllData(data == null ? Map.of() : data)
                    .build();
            try {
                FirebaseMessaging.getInstance().send(message);
            } catch (FirebaseMessagingException e) {
                if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                    // app uninstalled or FID no longer valid; stop sending to it
                    deviceTokenRepository.delete(deviceToken);
                    log.info("Removed unregistered device FID for {}", user.getEmail());
                } else {
                    log.error("Push failed for {}: {}", user.getEmail(), e.getMessage());
                }
            }
        }
    }
}