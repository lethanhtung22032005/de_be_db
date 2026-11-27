package vn.rikkei.cinemabox.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Đặt vé an toàn khi nhiều người đặt cùng lúc.
 *
 * <p>Cách chống bán vượt: cập nhật ghế bằng một câu UPDATE nguyên tử có điều kiện
 * {@code available_seats >= quantity}. Nếu 0 dòng bị ảnh hưởng nghĩa là thực sự không đủ ghế.
 *
 * <p>Hoàn tác khi thanh toán lỗi: trừ ghế, gọi cổng thanh toán và lưu vé nằm trong cùng một
 * transaction. Nếu {@link vn.rikkei.cinemabox.payment.PaymentFailedException} được ném ra,
 * toàn bộ transaction rollback nên số ghế trở về như cũ và không có vé CONFIRMED nào được lưu.
 */
@Service
public class BookingService {

    private static final String CONFIRMED = "CONFIRMED";
    private static final String CANCELLED = "CANCELLED";
    private static final int GOLD_DISCOUNT_PERCENT = 90;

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
    public BookingResponse create(CreateBookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));
        Showtime showtime = showtimeRepository.findById(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        int quantity = req.quantity();
        int updated = showtimeRepository.decrementSeats(showtime.getId(), quantity);
        if (updated == 0) {
            throw new NotEnoughSeatsException(
                    "Suất chiếu id=" + showtime.getId() + " không còn đủ ghế");
        }

        long totalAmount = showtime.getPrice() * quantity;
        if ("GOLD".equals(customer.getMemberLevel())) {
            totalAmount = totalAmount * GOLD_DISCOUNT_PERCENT / 100;
        }

        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(quantity);
        booking.setTotalAmount(totalAmount);
        booking.setStatus(CONFIRMED);
        booking.setPaymentRef(paymentRef);
        Booking saved = bookingRepository.save(booking);
        return BookingResponse.from(saved);
    }

    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        if (!CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException("Chỉ hủy được vé ở trạng thái CONFIRMED");
        }
        showtimeRepository.incrementSeats(booking.getShowtime().getId(), booking.getQuantity());
        booking.setStatus(CANCELLED);
        Booking saved = bookingRepository.save(booking);
        return BookingResponse.from(saved);
    }
}
