package com.omar.hotel_reservation.controllers;

import com.omar.hotel_reservation.dtos.request.ReservationPutRequestDTO;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.response.AvailableRoomResponseDTO;
import com.omar.hotel_reservation.dtos.response.ReservationGetResponseDTO;
import com.omar.hotel_reservation.dtos.response.ReservationResponseDTO;
import com.omar.hotel_reservation.dtos.response.UserReservationResponseDTO;
import com.omar.hotel_reservation.handler.ErrorMessage;
import com.omar.hotel_reservation.infra.security.AuthenticatedUser;
import com.omar.hotel_reservation.services.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reservation")
@RequiredArgsConstructor
@SecurityRequirement(name = "securityConfig")
@Tag(name = "ReservationController", description = "These endpoints are responsible for create, update and fetching data from Reservation entity")
public class ReservationController {

    private final ReservationService reservationService;

    @Operation(summary = "This endpoint is responsible for create a reservation",
            method = "POST",
            description = "Needs the permission reservation:create")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Operation successful"),
            @ApiResponse(responseCode = "400", description = "Bad request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ReservationResponseDTO> createReservation(@RequestBody @Valid ReservationRequestDTO reservationRequestDTO,
                                                                    @Parameter(hidden = true) JwtAuthenticationToken authentication){
        return new ResponseEntity<>(reservationService.createReservation(reservationRequestDTO, AuthenticatedUser.from(authentication)), HttpStatus.CREATED);
    }

    @Operation(summary = "This endpoint is responsible for cancel a reservation of the authenticated user",
            method = "POST",
            description = "Needs the permission reservation:cancel, and reservation:cancel-all when it belongs to another user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "400", description = "Bad request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @PostMapping("/cancel/{id}")
    public ResponseEntity<Void> cancelReservation(@PathVariable("id") Long id, @Parameter(hidden = true) JwtAuthenticationToken authentication){
        reservationService.cancelReservation(id, AuthenticatedUser.from(authentication));
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "This endpoint is responsible for update a reservation",
            method = "PUT",
            description = "Needs the permission reservation:update")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "400", description = "Bad request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> updateReservation(@RequestBody @Valid ReservationPutRequestDTO reservationPutRequestDTO){
        reservationService.updateReservation(reservationPutRequestDTO);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "This endpoint is responsible for get all reservations by user id",
            method = "GET",
            description = "Needs the permissions reservation:read and reservation:read-all")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/user/{user-id}")
    public ResponseEntity<List<UserReservationResponseDTO>> findReservationByUserId(@PathVariable("user-id") UUID userId){
        return ResponseEntity.ok(reservationService.findByUserId(userId));
    }

    @Operation(summary = "This endpoint is responsible for get all reservations of the authenticated user",
            method = "GET",
            description = "Needs the permission reservation:read")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/me")
    public ResponseEntity<List<UserReservationResponseDTO>> findMyReservations(@Parameter(hidden = true) JwtAuthenticationToken authentication){
        return ResponseEntity.ok(reservationService.findByUserId(AuthenticatedUser.from(authentication).id()));
    }

    @Operation(summary = "This endpoint is responsible for get all confirmed reservations of the authenticated user",
            method = "GET",
            description = "Needs the permission reservation:read")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/me/confirmed")
    public ResponseEntity<List<UserReservationResponseDTO>> findMyConfirmedReservations(@Parameter(hidden = true) JwtAuthenticationToken authentication){
        return ResponseEntity.ok(reservationService.findConfirmedByUserId(AuthenticatedUser.from(authentication).id()));
    }

    @Operation(summary = "This endpoint is responsible for get the rooms of a hotel available in a period, with the total of the stay",
            method = "GET",
            description = "Needs the permission room:read")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "400", description = "Bad request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/available-rooms")
    public ResponseEntity<List<AvailableRoomResponseDTO>> findAvailableRooms(
            @RequestParam Long hotelId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @FutureOrPresent(message = "Date of check in can't be in the past") LocalDate checkInDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOutDate
    ){
        return ResponseEntity.ok(reservationService.findAvailableRooms(hotelId, checkInDate, checkOutDate));
    }

    @Operation(summary = "This endpoint is responsible for get a reservation by their id",
            method = "GET",
            description = "Needs the permission reservation:read, or reservation:read-all when it belongs to another user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/{id}")
    public ResponseEntity<ReservationGetResponseDTO> findReservationById(@PathVariable("id") Long id, @Parameter(hidden = true) JwtAuthenticationToken authentication){
        return ResponseEntity.ok(reservationService.findById(id, AuthenticatedUser.from(authentication)));
    }
}
