package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingRequest;
import vn.rikkei.cinemabox.booking.BookingResponse;
import vn.rikkei.cinemabox.booking.BookingService;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.payment.PaymentFailedException;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/** Test các tình huống cơ bản của API đặt vé, gồm hoàn tác khi thanh toán lỗi. */
@SpringBootTest
class BookingServiceTest {

    @Autowired
    private BookingService bookingService;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private ShowtimeRepository showtimeRepository;
    @Autowired
    private MovieRepository movieRepository;
    @Autowired
    private RoomRepository roomRepository;

    /** Tạo suất chiếu riêng cho mỗi test để không phụ thuộc dữ liệu mẫu hay test khác. */
    private Showtime taoSuat(long price, int seats) {
        Showtime s = new Showtime();
        s.setMovie(movieRepository.findById(1L).orElseThrow());
        s.setRoom(roomRepository.findById(1L).orElseThrow());
        s.setStartTime(LocalDateTime.of(2027, 1, 1, 10, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimeRepository.save(s);
    }

    @Test
    void datVeHopLe_truGhe_vaTaoVeConfirmed() {
        Showtime s = taoSuat(100_000, 10);

        BookingResponse r = bookingService.book(new BookingRequest(2L, s.getId(), 2));

        assertEquals("CONFIRMED", r.status());
        assertNotNull(r.paymentRef());
        assertEquals(200_000L, r.totalAmount());
        assertEquals(8, showtimeRepository.findById(s.getId()).orElseThrow().getAvailableSeats());
        assertEquals(1, bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED"));
    }

    @Test
    void khachGold_duocGiam10PhanTram() {
        Showtime s = taoSuat(100_000, 10);

        // customer id=1 là GOLD trong dữ liệu mẫu
        BookingResponse r = bookingService.book(new BookingRequest(1L, s.getId(), 3));

        assertEquals(270_000L, r.totalAmount());
    }

    @Test
    void khongDuGhe_nemNotEnoughSeats_vaKhongDoiDuLieu() {
        Showtime s = taoSuat(100_000, 1);

        assertThrows(NotEnoughSeatsException.class,
                () -> bookingService.book(new BookingRequest(2L, s.getId(), 2)));

        assertEquals(1, showtimeRepository.findById(s.getId()).orElseThrow().getAvailableSeats());
        assertEquals(0, bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED"));
    }

    @Test
    void thanhToanThatBai_hoanTacDuLieu() {
        // 200.000 x 10 = 2.000.000 > 1.000.000 -> FakePaymentGateway từ chối
        Showtime s = taoSuat(200_000, 20);

        assertThrows(PaymentFailedException.class,
                () -> bookingService.book(new BookingRequest(2L, s.getId(), 10)));

        // Ghế giữ nguyên và không có vé CONFIRMED nào được lưu
        assertEquals(20, showtimeRepository.findById(s.getId()).orElseThrow().getAvailableSeats());
        assertEquals(0, bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED"));
    }
}
