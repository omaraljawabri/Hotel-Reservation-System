package com.omar.hotel_reservation.application.dto.request;

import com.omar.hotel_reservation.shared.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record PaymentRequestDTO(
        @NotNull(message = "Reservation id is required")
        @Schema(description = "Reservation id", example = "1", type = "long", requiredMode = Schema.RequiredMode.REQUIRED)
        Long reservationId,
        @NotNull(message = "Payment method is required")
        @Schema(description = "Payment method", example = "CREDIT_CARD", allowableValues = {"CREDIT_CARD", "DEBIT_CARD", "PAYPAL"}, type = "string", requiredMode = Schema.RequiredMode.REQUIRED)
        PaymentMethod paymentMethod
) {
}
