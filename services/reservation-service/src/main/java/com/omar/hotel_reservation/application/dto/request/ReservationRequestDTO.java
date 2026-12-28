package com.omar.hotel_reservation.application.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record ReservationRequestDTO(
        @NotNull(message = "Hotel id is required")
        @Schema(description = "Hotel id", example = "1", type = "long", requiredMode = Schema.RequiredMode.REQUIRED)
        Long hotelId,
        @NotNull(message = "Room id is required")
        @Schema(description = "Room id", example = "1", type = "long", requiredMode = Schema.RequiredMode.REQUIRED)
        Long roomId,
        @NotNull(message = "Date of check in is required")
        @FutureOrPresent(message = "Date of check in can't be in the past")
        @Schema(description = "Reservation check in date", example = "2027-01-26", type = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDate checkInDate,
        @NotNull(message = "Date of check out is required")
        @Schema(description = "Reservation check out date", example = "2027-01-28", type = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDate checkOutDate
) {
}
