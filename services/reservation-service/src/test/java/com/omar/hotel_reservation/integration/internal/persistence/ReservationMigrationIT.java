package com.omar.hotel_reservation.integration.internal.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest.postgres;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class ReservationMigrationIT {

    private static JdbcTemplate jdbcTemplate;

    @BeforeAll
    static void migrateWithInvalidReservations(){
        createDataSource(postgres.getJdbcUrl()).execute("CREATE DATABASE migration_test");
        jdbcTemplate = createDataSource(postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/migration_test"));
        migrate("3");
        reserve(50, "2030-01-01", "2030-01-10");
        reserve(50, "2030-01-05", "2030-01-08");
        reserve(51, "2030-02-10", "2030-02-01");
        reserve(51, "2030-02-01", "2030-02-01");
        reserve(52, "2030-03-01", "2030-03-05");
        migrate("latest");
    }

    @Test
    @DisplayName("old reservations that overlap or have an invalid period are kept and can be cancelled")
    void migrate_KeepsReservations_WhenTheyAreInvalid() {
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tb_reservation WHERE room_id IN (50, 51)", Integer.class)).isEqualTo(4);
        assertThat(jdbcTemplate.update("UPDATE tb_reservation SET status = 'CANCELLED' WHERE room_id IN (50, 51)")).isEqualTo(4);
    }

    @Test
    @DisplayName("new reservations are refused when they overlap or have an invalid period")
    void migrate_ProtectsNewReservations_WhenOldOnesAreInvalid() {
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> reserve(52, "2030-03-04", "2030-03-06"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> reserve(53, "2030-03-05", "2030-03-01"));
        reserve(52, "2030-03-05", "2030-03-06");
    }

    private static void migrate(String target){
        Flyway.configure().dataSource(jdbcTemplate.getDataSource()).target(target).load().migrate();
    }

    private static void reserve(int roomId, String checkIn, String checkOut){
        jdbcTemplate.update("INSERT INTO tb_reservation (hotel_id, room_id, user_id, check_in_date, check_out_date, booking_date, status) " +
                "VALUES (1, ?, gen_random_uuid(), ?::date, ?::date, now(), 'PENDING')", roomId, checkIn, checkOut);
    }

    private static JdbcTemplate createDataSource(String url){
        return new JdbcTemplate(new DriverManagerDataSource(url, postgres.getUsername(), postgres.getPassword()));
    }
}
