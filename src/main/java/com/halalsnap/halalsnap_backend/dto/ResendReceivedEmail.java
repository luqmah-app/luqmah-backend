package com.halalsnap.halalsnap_backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class ResendReceivedEmail {
    private List<String> to;
    private String subject;
    private String text;
}
