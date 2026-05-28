package org.example.back.interceptor;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WsMessage {
    private String type;
    private String clientMsgId;
    private Long conversationId;
    private Long receiverId;
    private String content;
    private Integer msgType;
    private Long messageId;
    private Integer unreadCount;
    private Long timestamp;
}
