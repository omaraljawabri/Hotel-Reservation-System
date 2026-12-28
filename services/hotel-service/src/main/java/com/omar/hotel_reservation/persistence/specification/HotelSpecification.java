package com.omar.hotel_reservation.persistence.specification;

import com.omar.hotel_reservation.persistence.entity.Hotel;
import com.omar.hotel_reservation.shared.enums.Category;
import com.omar.hotel_reservation.shared.enums.Status;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.ObjectUtils;

public final class HotelSpecification {

    private HotelSpecification(){
    }

    public static Specification<Hotel> countryEquals(String country){
        return attributeEquals("country", country);
    }

    public static Specification<Hotel> nameEquals(String name){
        return attributeEquals("name", name);
    }

    public static Specification<Hotel> stateEquals(String state){
        return attributeEquals("state", state);
    }

    public static Specification<Hotel> cityEquals(String city){
        return attributeEquals("city", city);
    }

    public static Specification<Hotel> statusEquals(Status status){
        return attributeEquals("status", status);
    }

    public static Specification<Hotel> categoryEquals(Category category){
        return attributeEquals("category", category);
    }

    private static Specification<Hotel> attributeEquals(String attribute, Object value){
        return (root, query, criteriaBuilder) -> ObjectUtils.isEmpty(value) ? null : criteriaBuilder.equal(root.get(attribute), value);
    }
}
