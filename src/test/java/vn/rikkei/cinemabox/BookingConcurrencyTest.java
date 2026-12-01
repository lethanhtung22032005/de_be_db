package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingRequest;
import vn.rikkei.cinemabox.booking.BookingService;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.payment.PaymentFailedException;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Test đồng thời: nhiều luồng cùng đặt vé một suất chiếu.
 * Bất biến kiểm tra: ghế ban đầu = ghế còn lại + tổng quantity vé CONFIRMED.
 */
@SpringBootTest
class BookingConcurrencyTest {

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

    private Showtime taoSuat(long price, int seats) {
        Showtime s = new Showtime();
        s.setMovie(movieRepository.findById(1L).orElseThrow());
        s.setRoom(roomRepository.findById(1L).orElseThrow());
        s.setStartTime(LocalDateTime.of(2027, 1, 2, 10, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimeRepository.save(s);
    }

    @Test
    void nhieuLuongCungDat_khongBanVuot_khongTuChoiNham() throws Exception {
        int gheBanDau = 5;
        Showtime s = taoSuat(100_000, gheBanDau);

        int soLuongRequest = 10;
        ExecutorService pool = Executors.newFixedThreadPool(soLuongRequest);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < soLuongRequest; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    bookingService.book(new BookingRequest(2L, s.getId(), 1));
                    return "OK";
                } catch (NotEnoughSeatsException e) {
                    return "HET_GHE";
                }
            }));
        }
        start.countDown();

        int ok = 0;
        int hetGhe = 0;
        for (Future<String> f : futures) {
            String ketQua = f.get(60, TimeUnit.SECONDS);
            if ("OK".equals(ketQua)) {
                ok++;
            } else if ("HET_GHE".equals(ketQua)) {
                hetGhe++;
            }
        }
        pool.shutdown();

        // Đúng 5 ghế bán được, 5 request còn lại bị 409 NOT_ENOUGH_SEATS
        assertEquals(gheBanDau, ok);
        assertEquals(soLuongRequest - gheBanDau, hetGhe);

        Showtime sau = showtimeRepository.findById(s.getId()).orElseThrow();
        assertEquals(0, sau.getAvailableSeats());

        long tongVeConfirmed = bookingRepository.sumQuantityByShowtimeIdAndStatus(s.getId(), "CONFIRMED");
        assertEquals(gheBanDau, tongVeConfirmed);
        // Bất biến: ghế ban đầu = ghế còn lại + vé CONFIRMED
        assertEquals(gheBanDau, sau.getAvailableSeats() + tongVeConfirmed);
        assertEquals(0, sau.getAvailableSeats());
    }

    @Test
    void dongThoiLanThanhToanLoi_duLieuVanDung() throws Exception {
        int gheBanDau = 50;
        Showtime s = taoSuat(200_000, gheBanDau);

        int soThanhCong = 10; // quantity 1 -> 200.000, thanh toán OK
        int soThanhToanLoi = 5; // quantity 6 -> 1.200.000 > 1.000.000, bị từ chối
        int tongRequest = soThanhCong + soThanhToanLoi;

        ExecutorService pool = Executors.newFixedThreadPool(tongRequest);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < soThanhCong; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                bookingService.book(new BookingRequest(2L, s.getId(), 1));
                return "OK";
            }));
        }
        for (int i = 0; i < soThanhToanLoi; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    bookingService.book(new BookingRequest(2L, s.getId(), 6));
                    return "LA";
                } catch (PaymentFailedException e) {
                    return "PAY_FAIL";
                }
            }));
        }
        start.countDown();

        int ok = 0;
        int payFail = 0;
        for (Future<String> f : futures) {
            String ketQua = f.get(60, TimeUnit.SECONDS);
            if ("OK".equals(ketQua)) {
                ok++;
            } else if ("PAY_FAIL".equals(ketQua)) {
                payFail++;
            }
        }
        pool.shutdown();

        assertEquals(soThanhCong, ok);
        assertEquals(soThanhToanLoi, payFail);

        Showtime sau = showtimeRepository.findById(s.getId()).orElseThrow();
        long tongVeConfirmed = bookingRepository.sumQuantityByShowtimeIdAndStatus(s.getId(), "CONFIRMED");

        // Chỉ các request thành công mới trừ ghế: 10 vé x 1
        assertEquals(soThanhCong, tongVeConfirmed);
        assertEquals(gheBanDau - soThanhCong, sau.getAvailableSeats());
        assertEquals(gheBanDau, sau.getAvailableSeats() + tongVeConfirmed);

        // Mọi vé CONFIRMED đều có payment_ref
        List<Booking> confirmed = bookingRepository.findByShowtimeIdAndStatus(s.getId(), "CONFIRMED");
        assertEquals(soThanhCong, confirmed.size());
        for (Booking b : confirmed) {
            assertNotNull(b.getPaymentRef());
            assertTrue(b.getPaymentRef().startsWith("PAY-"));
        }
    }
}
