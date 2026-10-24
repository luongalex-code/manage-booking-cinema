package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;

public interface HoldBookingCallback {
    void onSuccess(HoldBookingResponseDTO data);
    void onError(HoldBookingError error);
}
