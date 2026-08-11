package com.rajeshkawali.dto.chat;

import java.util.List;

public record ConversationHistoryResponse(String conversationId, List<ChatMessageDto> messages) {
}
