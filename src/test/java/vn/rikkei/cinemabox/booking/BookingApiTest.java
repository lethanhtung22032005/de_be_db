package vn.rikkei.cinemabox.booking;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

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

    private Showtime newShowtime(int seats, long price) {
        Showtime s = new Showtime();
        s.setMovie(movieRepository.findById(1L).orElseThrow());
        s.setRoom(roomRepository.findById(1L).orElseThrow());
        s.setStartTime(LocalDateTime.of(2027, 1, 1, 10, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimeRepository.saveAndFlush(s);
    }

    private long newCustomer(String level) throws Exception {
        String email = "bk-" + UUID.randomUUID() + "@example.com";
        String body = "{\"fullName\":\"Khach Test\",\"email\":\"" + email + "\""
                + (level == null ? "" : ",\"memberLevel\":\"" + level + "\"") + "}";
        String resp = mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return om.readTree(resp).get("id").asLong();
    }

    private String bookingBody(long customerId, long showtimeId, int quantity) {
        return "{\"customerId\":" + customerId + ",\"showtimeId\":" + showtimeId
                + ",\"quantity\":" + quantity + "}";
    }

    private int availableSeats(long showtimeId) throws Exception {
        String resp = mvc.perform(get("/api/showtimes/" + showtimeId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return om.readTree(resp).get("availableSeats").asInt();
    }

    @Test
    void datVeHopLe_tra201_vaTruGhe() throws Exception {
        Showtime s = newShowtime(10, 100000L);
        long cid = newCustomer("STANDARD");

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(cid, s.getId(), 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value((int) cid))
                .andExpect(jsonPath("$.showtimeId").value(s.getId().intValue()))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(200000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());

        assertEquals(8, availableSeats(s.getId()));
        assertEquals(1, bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED"));
    }

    @Test
    void khachGOLD_duocGiam10PhanTram() throws Exception {
        Showtime s = newShowtime(10, 100000L);
        long cid = newCustomer("GOLD");

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(cid, s.getId(), 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(180000));
    }

    @Test
    void khongDuGhe_tra409_vaKhongDoiDuLieu() throws Exception {
        Showtime s = newShowtime(1, 100000L);
        long cid = newCustomer("STANDARD");

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(cid, s.getId(), 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertEquals(1, availableSeats(s.getId()));
        assertEquals(0, bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED"));
    }

    @Test
    void thanhToanLoi_tra402_vaHoanTacDuLieu() throws Exception {
        Showtime s = newShowtime(10, 200000L);
        long cid = newCustomer("STANDARD");

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(cid, s.getId(), 10)))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        assertEquals(10, availableSeats(s.getId()));
        assertEquals(0, bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED"));
    }

    @Test
    void khachKhongTonTai_tra404() throws Exception {
        Showtime s = newShowtime(5, 100000L);

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(999999L, s.getId(), 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void suatChieuKhongTonTai_tra404() throws Exception {
        long cid = newCustomer("STANDARD");

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(cid, 999999L, 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void quantitySai_tra400_validationFailed() throws Exception {
        Showtime s = newShowtime(5, 100000L);
        long cid = newCustomer("STANDARD");

        mvc.perform(post("/api/bookings").contentType(JSON).content(bookingBody(cid, s.getId(), 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("quantity")));
    }

    @Test
    void huyVe_traLaiGhe_vaChanHuyLanHai() throws Exception {
        Showtime s = newShowtime(10, 100000L);
        long cid = newCustomer("STANDARD");

        String resp = mvc.perform(post("/api/bookings").contentType(JSON)
                        .content(bookingBody(cid, s.getId(), 2)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long bookingId = om.readTree(resp).get("id").asLong();
        assertEquals(8, availableSeats(s.getId()));

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals(10, availableSeats(s.getId()));

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    @Test
    void huyVeKhongTonTai_tra404() throws Exception {
        mvc.perform(post("/api/bookings/999999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void datVeDongThoi_khongBanVuot() throws Exception {
        Showtime s = newShowtime(5, 100000L);
        long cid = newCustomer("STANDARD");
        int attempts = 20;

        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    bookingService.create(new CreateBookingRequest(cid, s.getId(), 1));
                } catch (RuntimeException ignored) {
                    // Không đủ ghế là kết quả mong đợi cho các request thua.
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        int remaining = availableSeats(s.getId());
        long confirmed = bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED");
        assertEquals(0, remaining);
        assertEquals(5, confirmed);
        assertEquals(5, remaining + (int) confirmed);
    }

    @Test
    void dongThoiLanThanhToanLoi_duLieuVanDung() throws Exception {
        Showtime s = newShowtime(10, 300000L);
        long cid = newCustomer("STANDARD");
        int attempts = 10;

        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            final int quantity = (i % 2 == 0) ? 4 : 1;
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    bookingService.create(new CreateBookingRequest(cid, s.getId(), quantity));
                } catch (RuntimeException ignored) {
                    // quantity 4 vượt hạn mức thanh toán: mong đợi thất bại và hoàn tác.
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        int remaining = availableSeats(s.getId());
        long confirmed = bookingRepository.countByShowtimeIdAndStatus(s.getId(), "CONFIRMED");
        assertTrue(remaining >= 0, "số ghế còn lại không được âm");
        assertEquals(10, remaining + (int) confirmed);
    }
}
