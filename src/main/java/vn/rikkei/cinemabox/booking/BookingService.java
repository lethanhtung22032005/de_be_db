package vn.rikkei.cinemabox.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Đặt vé an toàn khi nhiều người đặt cùng lúc.
 *
 * <p>Chống bán vượt ghế bằng khoá bi quan trên dòng suất chiếu
 * ({@link ShowtimeRepository#findByIdForUpdate(Long)}). Mỗi transaction giữ khoá tới khi
 * commit/rollback nên các transaction khác phải chờ và luôn đọc available_seats mới nhất.
 * Không bao giờ bán vượt, không âm, không từ chối nhầm.
 *
 * <p>Hoàn tác khi thanh toán lỗi: {@link #book} chạy trong một transaction; nếu
 * PaymentGateway.charge ném PaymentFailedException thì toàn bộ thay đổi (trừ ghế, thêm vé)
 * bị rollback nên dữ liệu giữ nguyên.
 */
@Service
public class BookingService {

    private static final String CONFIRMED = "CONFIRMED";
    private static final String CANCELLED = "CANCELLED";
    private static final String GOLD = "GOLD";

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository,
                          CustomerRepository customerRepository,
                          ShowtimeRepository showtimeRepository,
                          PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public BookingResponse book(BookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));

        // Khoá bi quan: chỉ một transaction đặt vé trên suất này tại một thời điểm.
        Showtime showtime = showtimeRepository.findByIdForUpdate(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        int quantity = req.quantity();
        if (showtime.getAvailableSeats() < quantity) {
            throw new NotEnoughSeatsException("Suất chiếu id=" + req.showtimeId() + " không đủ ghế: còn "
                    + showtime.getAvailableSeats() + ", cần " + quantity);
        }

        long totalAmount = showtime.getPrice() * quantity;
        if (GOLD.equals(customer.getMemberLevel())) {
            totalAmount = totalAmount * 90 / 100; // giảm 10%, làm tròn xuống
        }

        // Cổng thanh toán có thể ném PaymentFailedException -> transaction rollback.
        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        showtime.setAvailableSeats(showtime.getAvailableSeats() - quantity);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(quantity);
        booking.setTotalAmount(totalAmount);
        booking.setStatus(CONFIRMED);
        booking.setPaymentRef(paymentRef);

        return BookingResponse.from(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public BookingResponse getById(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        return BookingResponse.from(booking);
    }

    /** Huỷ vé CONFIRMED: trả lại ghế và chuyển sang CANCELLED. */
    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));

        if (!CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException("Vé id=" + id + " không ở trạng thái CONFIRMED");
        }

        Showtime showtime = showtimeRepository.findByIdForUpdate(booking.getShowtime().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy suất chiếu id=" + booking.getShowtime().getId()));

        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());
        booking.setStatus(CANCELLED);

        return BookingResponse.from(bookingRepository.save(booking));
    }
}
