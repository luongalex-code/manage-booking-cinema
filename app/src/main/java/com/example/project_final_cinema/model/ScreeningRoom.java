package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

public class ScreeningRoom {
    @SerializedName("id")
    private String id;

    @SerializedName("cinema_id")
    private String cinemaId;

    @SerializedName("name")
    private String name;

    @SerializedName("screen_type")
    private String screenType;

    @SerializedName("is_active")
    private Boolean isActive;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName("updated_at")
    private String updatedAt;

    @SerializedName(value = "cinema", alternate = {"cinemas"})
    private Cinema cinema;

    public ScreeningRoom() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCinemaId() { return cinemaId; }
    public void setCinemaId(String cinemaId) { this.cinemaId = cinemaId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getScreenType() { return screenType != null ? screenType : "STANDARD"; }
    public void setScreenType(String screenType) { this.screenType = screenType; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public Cinema getCinema() { return cinema; }
    public void setCinema(Cinema cinema) { this.cinema = cinema; }

    public String getFormatDescription() {
        String type = getScreenType();
        switch (type) {
            case "IMAX": return "Định dạng IMAX 2D";
            case "THREE_D": return "Định dạng 3D Kỹ thuật số";
            case "VIP": return "Phòng chiếu VIP cao cấp";
            default: return "Tiêu chuẩn 2D";
        }
    }
}
