package com.example.project_final_cinema.data.dto;

import com.google.gson.annotations.SerializedName;

public class PostgrestErrorEnvelope {
    @SerializedName("code")
    private String code;

    @SerializedName("message")
    private String message;

    @SerializedName("hint")
    private String hint;

    @SerializedName("details")
    private String details;

    public PostgrestErrorEnvelope() {}

    public String getCode() { return code; }
    public String getMessage() { return message; }
    public String getHint() { return hint; }
    public String getDetails() { return details; }
}
