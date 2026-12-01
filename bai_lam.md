# Bài làm CinemaBox – Database + Backend

Họ tên: Lê Thanh Tùng
Mã sinh viên: PTIT-HN-171
Lớp: CNTT3

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/showtimes/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Đã hoàn thành 4.1 và 4.2; toàn bộ truy vấn đã chạy thử trên H2 chế độ MySQL.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Dùng khoá bi quan (pessimistic) trên dòng suất chiếu: `ShowtimeRepository.findByIdForUpdate` phát
`SELECT ... FOR UPDATE`. Mỗi transaction đặt vé giữ khoá tới khi commit/rollback, nên các request
khác phải chờ và luôn đọc `available_seats` mới nhất. Nhờ vậy không bao giờ bán vượt, `available_seats`
không âm, và chỉ trả 409 NOT_ENOUGH_SEATS khi thật sự không đủ ghế (không từ chối nhầm). Đã kiểm chứng
bằng `BookingConcurrencyTest` (10 luồng tranh 5 ghế → đúng 5 vé, 0 ghế còn; bất biến
"ghế ban đầu = ghế còn lại + tổng vé CONFIRMED" luôn đúng).

### Cách bạn hoàn tác khi thanh toán lỗi

`BookingService.book` chạy trong một `@Transactional`. Khi `PaymentGateway.charge` ném
`PaymentFailedException`, transaction bị rollback nên phần trừ ghế và vé CONFIRMED vừa tạo đều bị huỷ,
dữ liệu giữ nguyên; `GlobalExceptionHandler` trả 402 PAYMENT_FAILED. Đã kiểm chứng bằng test
`thanhToanThatBai_hoanTacDuLieu` (đặt 10 vé giá 200.000 → 2.000.000 vượt hạn mức 1.000.000, ghế không đổi,
không có vé CONFIRMED nào).

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- `BookingServiceTest`
  - `datVeHopLe_truGhe_vaTaoVeConfirmed`: đặt vé hợp lệ trừ ghế, lưu vé CONFIRMED có payment_ref, đúng tiền.
  - `khachGold_duocGiam10PhanTram`: khách GOLD được giảm 10% (làm tròn xuống).
  - `khongDuGhe_nemNotEnoughSeats_vaKhongDoiDuLieu`: không đủ ghế ném NotEnoughSeats, dữ liệu không đổi.
  - `thanhToanThatBai_hoanTacDuLieu`: thanh toán bị từ chối thì hoàn tác toàn bộ.
- `BookingConcurrencyTest`
  - `nhieuLuongCungDat_khongBanVuot_khongTuChoiNham`: 10 luồng cùng đặt 1 suất 5 ghế.
  - `dongThoiLanThanhToanLoi_duLieuVanDung`: đồng thời lẫn request thanh toán lỗi, dữ liệu vẫn cân.
- `CustomerApiTest`: tạo hợp lệ 201/mặc định STANDARD, validation 400 kèm details, trùng email 409,
  JSON hỏng 400, page âm/sai kiểu 400, danh sách mặc định sắp theo id, 404.
- `ShowtimeApiTest`: GET /api/showtimes/{id} đủ 6 trường đúng giá trị/định dạng; id không tồn tại 404.

### Nhật ký dùng AI

Pha 2 (mức AI-2): mình dùng AI để gợi ý cách làm và review code. Mỗi dòng ghi prompt đã hỏi, gợi ý nhận được, quyết định giữ/sửa/bỏ và cách kiểm chứng.

| # | Prompt đã hỏi AI | AI gợi ý gì | Giữ / Sửa / Bỏ — vì sao và kiểm chứng |
|---|---|---|---|
| 1 | "Viết POST /api/bookings: totalAmount = price × quantity, GOLD giảm 10% làm tròn xuống, gọi PaymentGateway.charge, lưu vé CONFIRMED có payment_ref, trừ available_seats; nếu charge ném PaymentFailedException thì hoàn tác toàn bộ." | Đặt cả method trong `@Transactional`; chỉ trừ ghế sau khi charge thành công; để exception unchecked rollback. | **Giữ.** Không tự bắt exception rồi trả ghế thủ công. Kiểm chứng: `BookingServiceTest.thanhToanThatBai_hoanTacDuLieu` — 10 vé × 200.000 = 2.000.000 > hạn mức 1.000.000, ghế giữ nguyên 20 và 0 vé CONFIRMED. |
| 2 | "Nhiều người bấm đặt cùng lúc vào một suất chiếu: chống bán vượt ghế và tránh available_seats âm thế nào? Gợi ý cách đơn giản, dễ chứng minh." | Khoá bi quan `SELECT ... FOR UPDATE` trên dòng showtime (`findByIdForUpdate`) để tuần tự hoá; hoặc optimistic `@Version` + retry. | **Giữ khoá bi quan, bỏ optimistic** vì phải tự viết retry, khó chứng minh. Kiểm chứng: `BookingConcurrencyTest.nhieuLuongCungDat_khongBanVuot_khongTuChoiNham` — 10 luồng tranh 5 ghế → đúng 5 vé CONFIRMED, còn 0 ghế; bất biến "ghế ban đầu = ghế còn lại + Σ quantity CONFIRMED" đúng. |
| 3 | "Rà API khách hàng: JSON hỏng, page âm, size ngoài 1..50, memberLevel lạ, email trùng phải trả ApiError đúng mã và không được 500." | Thêm handler `HttpMessageNotReadable`/`MethodArgumentTypeMismatch`; ném `BadRequestException` cho page/size; `ConflictException` cho email; map `details` theo tên trường. | **Giữ và sửa:** tự thêm validate page/size trong service (không chỉ dựa vào Spring) và kiểm tra email trùng trước khi save. Kiểm chứng: `CustomerApiTest` 8 test xanh (201/mặc định STANDARD, 400 + details, 409, JSON hỏng, page âm/sai kiểu, sắp theo id, 404). |
| 4 | "Thêm POST /api/bookings/{id}/cancel: chỉ hủy vé CONFIRMED, cộng lại ghế, đổi CANCELLED; vé không tồn tại 404, sai trạng thái 409 INVALID_STATE. Hủy đồng thời có cần khoá không?" | Khoá booking bằng `PESSIMISTIC_WRITE` rồi khoá showtime, kiểm tra status trước khi cộng ghế để tránh hoàn ghế hai lần. | **Giữ.** Kiểm chứng bằng curl: hủy lần 1 trả 200 + status CANCELLED và ghế tăng lại; hủy lần 2 trả 409 INVALID_STATE. |
| 5 | "Viết test JUnit 5 cho tình huống khó: thanh toán bị từ chối phải hoàn tác; nhiều luồng cùng đặt một suất; đồng thời lẫn request thanh toán lỗi. Kiểm tra bất biến số ghế." | Dùng `@SpringBootTest`, tạo showtime riêng mỗi test, `ExecutorService` + `CountDownLatch`, kiểm tra Σ quantity CONFIRMED và payment_ref. | **Giữ.** Kiểm chứng: `mvn test` chạy 18 test, 0 failure (`BookingServiceTest` 4, `BookingConcurrencyTest` 2, `CustomerApiTest` 8, `ShowtimeApiTest` 2, `TuKiemTraTest` 2). |
| 6 | "Làm sao chặn available_seats âm ngay ở tầng cơ sở dữ liệu?" | Thêm ràng buộc `CHECK (available_seats >= 0)` trong `schema.sql`. | **Giữ.** Được phép ở Mục 3.4 (chỉ thêm ràng buộc). Kiểm chứng: `UPDATE showtimes SET available_seats = -1` bị H2 từ chối. |
