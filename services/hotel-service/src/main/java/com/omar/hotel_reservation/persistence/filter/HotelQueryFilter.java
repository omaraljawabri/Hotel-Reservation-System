package com.omar.hotel_reservation.persistence.filter;

import com.omar.hotel_reservation.entities.Category;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.persistence.entity.Hotel;
import lombok.Data;
import org.springframework.data.jpa.domain.Specification;

import static com.omar.hotel_reservation.persistence.specification.HotelSpecification.*;

@Data
public class HotelQueryFilter {

    private String name;
    private String country;
    private String state;
    private String city;
    private Status status;
    private Category category;

    public Specification<Hotel> toSpecification(){
        return countryEquals(country)
                .and(nameEquals(name))
                .and(stateEquals(state))
                .and(cityEquals(city))
                .and(statusEquals(status))
                .and(categoryEquals(category));
    }
}
