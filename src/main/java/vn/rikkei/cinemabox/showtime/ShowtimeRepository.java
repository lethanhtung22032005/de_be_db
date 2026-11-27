package vn.rikkei.cinemabox.showtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    /**
     * Trừ ghế một cách nguyên tử: chỉ cập nhật khi còn đủ ghế.
     *
     * @return số dòng cập nhật được; 0 nghĩa là không đủ ghế (hoặc không tồn tại)
     */
    @Modifying
    @Query("UPDATE Showtime s SET s.availableSeats = s.availableSeats - :quantity "
            + "WHERE s.id = :id AND s.availableSeats >= :quantity")
    int decrementSeats(@Param("id") Long id, @Param("quantity") int quantity);

    /** Trả lại ghế khi hủy vé. */
    @Modifying
    @Query("UPDATE Showtime s SET s.availableSeats = s.availableSeats + :quantity WHERE s.id = :id")
    int incrementSeats(@Param("id") Long id, @Param("quantity") int quantity);
}
