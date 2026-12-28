package com.omar.hotel_reservation.dtos.request;

import com.omar.hotel_reservation.entities.Status;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReservationPutRequestDTO(
        @NotNull(message = "Id is required")
        @Schema(description = "Reservation id", example = "1", type = "long", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Hotel id", example = "1", type = "long", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long hotelId,
        @Schema(description = "Room id", example = "1", type = "long", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long roomId,
        @Schema(description = "Reservation check in date", example = "2027-01-26", type = "date", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate checkInDate,
        @Schema(description = "Reservation check out date", example = "2027-01-28", type = "date", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate checkOutDate,
        @Schema(description = "Reservation status", example = "PENDING", allowableValues = {"PENDING", "CANCELLED", "CONFIRMED"}, type = "string", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Status status,

        @Schema(description = "Total known by who is updating. The update is refused when the reservation has a different one", example = "351.00", type = "BigDecimal", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal expectedTotalAmount,

        @Schema(description = "Currency of the total known by who is updating", example = "BRL", type = "string", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String expectedCurrency
) {
}
