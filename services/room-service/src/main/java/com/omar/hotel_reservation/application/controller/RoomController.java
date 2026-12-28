package com.omar.hotel_reservation.application.controller;

import com.omar.hotel_reservation.application.dto.request.RoomPutRequestDTO;
import com.omar.hotel_reservation.application.dto.request.RoomRequestDTO;
import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import com.omar.hotel_reservation.domain.service.RoomService;
import com.omar.hotel_reservation.persistence.entity.Room;
import com.omar.hotel_reservation.shared.enums.RoomType;
import com.omar.hotel_reservation.shared.exception.ErrorMessage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/room")
@RequiredArgsConstructor
@SecurityRequirement(name = "securityConfig")
@Tag(name = "RoomController", description = "These endpoints are responsible for create, update and fetch data from Room Entity")
public class RoomController {

    private final RoomService roomService;

    @Operation(summary = "This endpoint is responsible for create a room",
            method = "POST")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RoomResponseDTO> createRoom(@RequestBody @Valid RoomRequestDTO roomRequestDTO){
        return new ResponseEntity<>(roomService.createRoom(roomRequestDTO), HttpStatus.CREATED);
    }

    @Operation(summary = "This endpoint is responsible for update a room",
            method = "PUT",
            description = "Existing reservations keep the hotel where they were made")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RoomResponseDTO> updateRoom(@RequestBody @Valid RoomPutRequestDTO roomPutRequestDTO){
        return ResponseEntity.ok(roomService.updateRoom(roomPutRequestDTO));
    }

    @Operation(summary = "This endpoint is responsible for get all rooms paginated by hotel id",
            method = "GET")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/hotel/{hotel-id}")
    public ResponseEntity<Page<Room>> findRoomsByHotelId(
            @PathVariable("hotel-id") Long hotelId,
            @RequestParam int page,
            @RequestParam int quantity
    ){
        return ResponseEntity.ok(roomService.findRoomsByHotelId(hotelId, page, quantity));
    }

    @Operation(summary = "This endpoint is responsible for get all rooms in operation by hotel id, no matter their reservations",
            method = "GET")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/available/{hotel-id}")
    public ResponseEntity<List<Room>> findRoomsAvailableByHotelId(@PathVariable("hotel-id") Long hotelId){
        return ResponseEntity.ok(roomService.findRoomsAvailableByHotelId(hotelId));
    }

    @Operation(summary = "This endpoint is responsible for get a room by their id",
            method = "GET")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorMessage.class))),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/{id}")
    public ResponseEntity<Room> findRoomById(@PathVariable("id") Long id){
        return ResponseEntity.ok(roomService.findById(id));
    }

    @Operation(summary = "This endpoint is responsible for get all rooms paginated",
            method = "GET")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping
    public ResponseEntity<Page<Room>> findAllPaginated(@RequestParam int page, @RequestParam int quantity){
        return ResponseEntity.ok(roomService.findAllPaginated(page, quantity));
    }

    @Operation(summary = "This endpoint is responsible for get all rooms by their type",
            method = "GET")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/type")
    public ResponseEntity<List<Room>> findRoomsByType(@RequestParam RoomType type){
        return ResponseEntity.ok(roomService.findRoomsByType(type));
    }

    @Operation(summary = "This endpoint is responsible for get many rooms by their ids in a single request",
            method = "GET",
            description = "Accepts up to 100 ids, and the ones that don't exist are left out of the answer")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Operation successful"),
            @ApiResponse(responseCode = "400", description = "Bad request"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "500", description = "Error during operation(Internal server error)")
    })
    @GetMapping("/batch")
    public ResponseEntity<List<Room>> findRoomsByIds(@RequestParam @Size(min = 1, max = 100) List<Long> ids){
        return ResponseEntity.ok(roomService.findAllByIds(ids));
    }
}
