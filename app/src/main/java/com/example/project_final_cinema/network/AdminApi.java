package com.example.project_final_cinema.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.POST;

public interface AdminApi {
    @POST("rpc/admin_dashboard_stats")
    Call<JsonObject> getDashboard(@Body EmptyBody body);

    @POST("rpc/admin_list_entities")
    Call<JsonArray> list(@Body EntityRequest request);

    @POST("rpc/admin_save_entity")
    Call<JsonObject> save(@Body SaveRequest request);

    @POST("rpc/admin_archive_entity")
    Call<JsonObject> archive(@Body ArchiveRequest request);

    @POST("rpc/admin_cancel_booking")
    Call<JsonObject> cancelBooking(@Body CancelBookingRequest request);

    @POST("rpc/admin_check_in_booking")
    Call<JsonObject> checkInBooking(@Body CheckInRequest request);

    @POST("rpc/admin_save_cinema")
    Call<JsonObject> saveCinema(@Body CinemaSaveRequest request);

    @POST("rpc/admin_archive_cinema")
    Call<JsonObject> archiveCinema(@Body CinemaArchiveRequest request);

    final class EmptyBody {}
    final class EntityRequest {
        @SerializedName("p_entity") final String entity;
        public EntityRequest(String entity) { this.entity = entity; }
    }
    final class SaveRequest {
        @SerializedName("p_entity") final String entity;
        @SerializedName("p_payload") final JsonObject payload;
        public SaveRequest(String entity, JsonObject payload) { this.entity = entity; this.payload = payload; }
    }
    final class ArchiveRequest {
        @SerializedName("p_entity") final String entity;
        @SerializedName("p_id") final String id;
        public ArchiveRequest(String entity, String id) { this.entity = entity; this.id = id; }
    }
    final class CancelBookingRequest {
        @SerializedName("p_booking_id") final String bookingId;
        @SerializedName("p_reason") final String reason;
        public CancelBookingRequest(String bookingId, String reason) { this.bookingId = bookingId; this.reason = reason; }
    }
    final class CheckInRequest {
        @SerializedName("p_booking_id") final String bookingId;
        @SerializedName("p_booking_code") final String bookingCode;
        public CheckInRequest(String bookingId, String bookingCode) {
            this.bookingId = bookingId;
            this.bookingCode = bookingCode;
        }
    }
    final class CinemaSaveRequest {
        @SerializedName("p_payload") final JsonObject payload;
        public CinemaSaveRequest(JsonObject payload) { this.payload = payload; }
    }
    final class CinemaArchiveRequest {
        @SerializedName("p_id") final String id;
        public CinemaArchiveRequest(String id) { this.id = id; }
    }
}
