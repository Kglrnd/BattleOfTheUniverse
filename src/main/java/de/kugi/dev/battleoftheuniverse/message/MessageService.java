package de.kugi.dev.battleoftheuniverse.message;

import de.kugi.dev.battleoftheuniverse.message.dto.MessageView;
import de.kugi.dev.battleoftheuniverse.message.dto.SendMessageRequest;
import de.kugi.dev.battleoftheuniverse.message.dto.SupportRequest;
import de.kugi.dev.battleoftheuniverse.message.dto.UnreadCountView;
import de.kugi.dev.battleoftheuniverse.user.Role;
import de.kugi.dev.battleoftheuniverse.user.User;
import de.kugi.dev.battleoftheuniverse.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MessageService {

    private static final String SYSTEM_SENDER_LABEL = "System";

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final MessageSource messageSource;

    @Transactional
    public MessageView send(Long senderUserId, String senderUsername, SendMessageRequest request) {
        User recipient = userRepository.findByUsername(request.recipientUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient not found"));
        if (recipient.getId().equals(senderUserId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot send a message to yourself");
        }

        Message message = messageRepository.save(new Message(senderUserId, recipient.getId(),
                request.subject(), request.body(), MessageType.PLAYER, Instant.now()));
        return new MessageView(message.getId(), senderUsername, recipient.getUsername(),
                message.getSubject(), message.getBody(), message.getType(), message.getSentAt(), message.getReadAt());
    }

    /**
     * Delivers a support request to every active admin (except the sender), as a {@link MessageType#SUPPORT}
     * message with the subject prefixed in each admin's language and the client context appended to the body.
     * Admins reply with an ordinary player message.
     */
    @Transactional
    public void sendSupportRequest(Long senderUserId, SupportRequest request) {
        List<User> admins = userRepository.findByRoleAndActiveTrue(Role.ADMIN).stream()
                .filter(admin -> !admin.getId().equals(senderUserId))
                .toList();
        if (admins.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No support contact available");
        }

        Instant now = Instant.now();
        for (User admin : admins) {
            Locale locale = resolveLocale(admin.getId());
            String subject = request.subject() == null || request.subject().isBlank()
                    ? messageSource.getMessage("message.support.subjectDefault", null, locale)
                    : messageSource.getMessage("message.support.subject", new Object[]{request.subject().strip()}, locale);
            String body = request.context() == null || request.context().isBlank()
                    ? request.body()
                    : request.body() + "\n\n---\n" + messageSource.getMessage("message.support.context", null, locale)
                            + ": " + request.context().strip();
            messageRepository.save(new Message(senderUserId, admin.getId(), subject, body, MessageType.SUPPORT, now));
        }
    }

    /**
     * Renders the subject/body for the recipient's preferred language before persisting -
     * rendering happens once, at write time, so {@link Message#getSubject()}/{@link Message#getBody()}
     * stay plain already-localized text (no template/locale concept downstream of this).
     */
    @Transactional
    public void sendSystemMessage(Long recipientUserId, String subjectKey, Object[] subjectArgs, String bodyKey, Object[] bodyArgs) {
        Locale locale = resolveLocale(recipientUserId);
        String body = messageSource.getMessage(bodyKey, bodyArgs, locale);
        sendSystemMessage(recipientUserId, subjectKey, subjectArgs, body);
    }

    /** For listeners that assemble a multi-section body themselves (via {@link #translate}) rather than a single template key. */
    @Transactional
    public void sendSystemMessage(Long recipientUserId, String subjectKey, Object[] subjectArgs, String preRenderedBody) {
        Locale locale = resolveLocale(recipientUserId);
        String subject = messageSource.getMessage(subjectKey, subjectArgs, locale);
        messageRepository.save(new Message(null, recipientUserId, subject, preRenderedBody, MessageType.SYSTEM, Instant.now()));
    }

    /** Public so listeners that build a multi-section body themselves can resolve it once and reuse it across several {@link #translate} calls. */
    public Locale resolveLocale(Long userId) {
        return userRepository.findById(userId)
                .map(User::getPreferredLanguage)
                .map(Locale::forLanguageTag)
                .orElse(Locale.ENGLISH);
    }

    /** For listeners that need translated fragments (section headers, "None", resource labels) inline in a body they build themselves. */
    public String translate(Locale locale, String key, Object... args) {
        return messageSource.getMessage(key, args, locale);
    }

    /** Admin-triggered game reset: clears every message, game-wide. */
    @Transactional
    public void wipeAll() {
        messageRepository.deleteAll();
    }

    public List<MessageView> inbox(Long userId, String username) {
        List<Message> messages = messageRepository.findByRecipientUserIdOrderBySentAtDesc(userId);
        Map<Long, String> usernamesById = resolveUsernames(messages, Message::getSenderUserId);
        return messages.stream()
                .map(m -> new MessageView(m.getId(),
                        m.getSenderUserId() == null ? SYSTEM_SENDER_LABEL : usernamesById.getOrDefault(m.getSenderUserId(), "unknown"),
                        username, m.getSubject(), m.getBody(), m.getType(), m.getSentAt(), m.getReadAt()))
                .toList();
    }

    public List<MessageView> sent(Long userId, String username) {
        List<Message> messages = messageRepository.findBySenderUserIdOrderBySentAtDesc(userId);
        Map<Long, String> usernamesById = resolveUsernames(messages, Message::getRecipientUserId);
        return messages.stream()
                .map(m -> new MessageView(m.getId(), username,
                        usernamesById.getOrDefault(m.getRecipientUserId(), "unknown"),
                        m.getSubject(), m.getBody(), m.getType(), m.getSentAt(), m.getReadAt()))
                .toList();
    }

    public UnreadCountView unreadCount(Long userId) {
        return new UnreadCountView(messageRepository.countByRecipientUserIdAndReadAtIsNull(userId),
                messageRepository.countByRecipientUserIdAndTypeAndReadAtIsNull(userId, MessageType.SUPPORT));
    }

    @Transactional
    public MessageView markRead(Long userId, String username, Long messageId) {
        Message message = messageRepository.findByIdAndRecipientUserId(messageId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found"));
        if (message.getReadAt() == null) {
            message.setReadAt(Instant.now());
            messageRepository.save(message);
        }

        String senderUsername = message.getSenderUserId() == null ? SYSTEM_SENDER_LABEL
                : userRepository.findById(message.getSenderUserId()).map(User::getUsername).orElse("unknown");
        return new MessageView(message.getId(), senderUsername, username,
                message.getSubject(), message.getBody(), message.getType(), message.getSentAt(), message.getReadAt());
    }

    private Map<Long, String> resolveUsernames(List<Message> messages, Function<Message, Long> idExtractor) {
        Set<Long> ids = messages.stream().map(idExtractor).filter(Objects::nonNull).collect(Collectors.toSet());
        return userRepository.findAllById(ids).stream().collect(Collectors.toMap(User::getId, User::getUsername));
    }
}
