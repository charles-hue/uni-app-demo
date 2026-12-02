package com.uniapp.common.message;

import java.io.Serializable;

public class Message implements Serializable {

    private static final long serialVersionUID = 1L;
    private final Serializable payload;
    private final MessageType type;

    public Serializable getPayload() {
        return payload;
    }

    public MessageType getType() {
        return type;
    }

    public Message(MessageType type, Serializable payload) {
        this.payload = payload;
        this.type = type;
    }

    @Override
    public String toString() {
        return "Message[" + type + "]";
    }
}
