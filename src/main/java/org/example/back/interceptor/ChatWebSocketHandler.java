package org.example.back.interceptor;

import lombok.RequiredArgsConstructor;
import org.example.back.domain.entity.Message;
import org.example.back.service.ConversationService;
import org.example.back.service.MessageService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private final MessageService messageService;
    private final ConversationService conversationService;

    private final ConcurrentHashMap<Long, Set<WebSocketSession>> userSessions = new ConcurrentHashMap<>();

    private static final Pattern TYPE_PATTERN = Pattern.compile("\"type\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern CLIENT_MSG_ID_PATTERN = Pattern.compile("\"clientMsgId\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern RECEIVER_ID_PATTERN = Pattern.compile("\"receiverId\"\\s*:\\s*(\\d+)");
    private static final Pattern CONVERSATION_ID_PATTERN = Pattern.compile("\"conversationId\"\\s*:\\s*(\\d+)");
    private static final Pattern CONTENT_PATTERN = Pattern.compile("\"content\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL);
    private static final Pattern MSG_TYPE_PATTERN = Pattern.compile("\"msgType\"\\s*:\\s*(\\d+)");

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long userId = getUserId(session);
        if (userId == null) {
            session.close();
            return;
        }
        userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
        sendJson(session, buildUnreadCountJson(conversationService.getUnreadCount(userId)));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        Long senderId = getUserId(session);
        if (senderId == null) {
            session.close();
            return;
        }
        String payload = message.getPayload();
        String type = extractString(payload, TYPE_PATTERN);
        if (type == null || type.isBlank()) {
            return;
        }
        switch (type) {
            case "HEARTBEAT" -> {
                sendJson(session, "{\"type\":\"PONG\",\"timestamp\":" + System.currentTimeMillis() + "}");
            }
            case "READ" -> {
                Long conversationId = extractLong(payload, CONVERSATION_ID_PATTERN);
                if (conversationId == null) {
                    return;
                }
                conversationService.markRead(conversationId, senderId);
                pushUnreadCount(senderId);
            }
            case "CHAT" -> handleChat(senderId, payload);
            default -> {
            }
        }
    }

    private void handleChat(Long senderId, String payload) throws Exception {
        Long receiverId = extractLong(payload, RECEIVER_ID_PATTERN);
        if (receiverId == null) {
            return;
        }
        String content = extractString(payload, CONTENT_PATTERN);
        String clientMsgId = extractString(payload, CLIENT_MSG_ID_PATTERN);
        Integer msgType = extractInt(payload, MSG_TYPE_PATTERN);
        MessageService.SavedMessage saved = messageService.saveChatMessage(
                senderId,
                receiverId,
                unescapeJsonString(content),
                msgType,
                unescapeJsonString(clientMsgId)
        );
        Message m = saved.message();

        String out = buildChatJson(saved.conversationId(), m);
        pushToUser(receiverId, out);
        pushToUser(senderId, out);

        pushUnreadCount(receiverId);
        pushUnreadCount(senderId);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = getUserId(session);
        if (userId == null) {
            return;
        }
        Set<WebSocketSession> sessions = userSessions.get(userId);
        if (sessions == null) {
            return;
        }
        sessions.remove(session);
        if (sessions.isEmpty()) {
            userSessions.remove(userId);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        afterConnectionClosed(session, CloseStatus.SERVER_ERROR);
        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }

    private void pushUnreadCount(Long userId) throws Exception {
        pushToUser(userId, buildUnreadCountJson(conversationService.getUnreadCount(userId)));
    }

    private void pushToUser(Long userId, String payload) throws Exception {
        Set<WebSocketSession> sessions = userSessions.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        TextMessage textMessage = new TextMessage(payload);
        for (WebSocketSession s : sessions) {
            if (s == null) {
                continue;
            }
            if (!s.isOpen()) {
                sessions.remove(s);
                continue;
            }
            s.sendMessage(textMessage);
        }
        if (sessions.isEmpty()) {
            userSessions.remove(userId);
        }
    }

    private void sendJson(WebSocketSession session, String json) throws Exception {
        session.sendMessage(new TextMessage(json));
    }

    private Long getUserId(WebSocketSession session) {
        Object v = session.getAttributes().get("userId");
        if (v instanceof Long l) {
            return l;
        }
        if (v instanceof Integer i) {
            return i.longValue();
        }
        return null;
    }

    private String buildUnreadCountJson(int unreadCount) {
        return "{\"type\":\"UNREAD_COUNT\",\"unreadCount\":" + unreadCount + ",\"timestamp\":" + System.currentTimeMillis() + "}";
    }

    private String buildChatJson(Long conversationId, Message m) {
        return "{"
                + "\"type\":\"CHAT\","
                + "\"clientMsgId\":\"" + escapeJson(m.getClientMsgId()) + "\","
                + "\"conversationId\":" + conversationId + ","
                + "\"receiverId\":" + m.getReceiverId() + ","
                + "\"content\":\"" + escapeJson(m.getContent()) + "\","
                + "\"msgType\":" + (m.getType() == null ? 1 : m.getType()) + ","
                + "\"messageId\":" + m.getId() + ","
                + "\"timestamp\":" + System.currentTimeMillis()
                + "}";
    }

    private String extractString(String json, Pattern p) {
        if (json == null) {
            return null;
        }
        Matcher m = p.matcher(json);
        if (!m.find()) {
            return null;
        }
        return m.group(1);
    }

    private Long extractLong(String json, Pattern p) {
        String v = extractString(json, p);
        if (v == null) {
            return null;
        }
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer extractInt(String json, Pattern p) {
        String v = extractString(json, p);
        if (v == null) {
            return null;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private String unescapeJsonString(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (i + 1 >= s.length()) {
                sb.append('\\');
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case '\\' -> sb.append('\\');
                case '"' -> sb.append('"');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (i + 4 < s.length()) {
                        String hex = s.substring(i + 1, i + 5);
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        } catch (NumberFormatException ex) {
                            sb.append("\\u").append(hex);
                            i += 4;
                        }
                    } else {
                        sb.append("\\u");
                    }
                }
                default -> sb.append(n);
            }
        }
        return sb.toString();
    }
}
