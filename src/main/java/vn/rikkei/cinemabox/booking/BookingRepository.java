package vn.rikkei.cinemabox.booking;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    /** Khoá bi quan dòng vé (dùng khi huỷ để tránh hoàn ghế hai lần). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    long countByShowtimeIdAndStatus(Long showtimeId, String status);

    List<Booking> findByShowtimeIdAndStatus(Long showtimeId, String status);

    @Query("select coalesce(sum(b.quantity), 0) from Booking b "
            + "where b.showtime.id = :showtimeId and b.status = :status")
    long sumQuantityByShowtimeIdAndStatus(@Param("showtimeId") Long showtimeId, @Param("status") String status);
}
