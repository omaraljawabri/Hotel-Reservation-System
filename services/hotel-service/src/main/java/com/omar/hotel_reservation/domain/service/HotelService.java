package com.omar.hotel_reservation.domain.service;

import com.omar.hotel_reservation.application.dto.request.HotelPutRequestDTO;
import com.omar.hotel_reservation.application.dto.request.HotelRequestDTO;
import com.omar.hotel_reservation.persistence.entity.Hotel;
import com.omar.hotel_reservation.persistence.filter.HotelQueryFilter;
import com.omar.hotel_reservation.persistence.repository.HotelRepository;
import com.omar.hotel_reservation.shared.mapper.HotelMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class HotelService {

    private final HotelRepository hotelRepository;
    private final HotelMapper mapper;

    public Hotel createHotel(HotelRequestDTO hotelRequestDTO) {
        return hotelRepository.save(mapper.toHotel(hotelRequestDTO));
    }

    public Hotel findById(Long id) {
        return hotelRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Hotel with id: %d not found", id)));
    }

    public List<Hotel> findAllByIds(List<Long> ids) {
        return hotelRepository.findAllById(ids);
    }

    public Page<Hotel> findAll(int page, int quantity){
        return hotelRepository.findAll(PageRequest.of(page, quantity));
    }

    public Hotel updateHotel(HotelPutRequestDTO hotelPutRequestDTO) {
        Hotel hotel = findById(hotelPutRequestDTO.id());
        mapper.updateHotel(hotelPutRequestDTO, hotel);
        return hotelRepository.save(hotel);
    }

    public List<Hotel> findByFilters(HotelQueryFilter hotelQueryFilter) {
        return hotelRepository.findAll(hotelQueryFilter.toSpecification());
    }
}
