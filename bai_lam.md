# Bài làm CinemaBox – Database + Backend

Họ tên: Lê Thanh Tùng
Mã sinh viên:PTIT-HN-171
Lớp:CNTT3

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/showtimes/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Tôi dùng một câu `UPDATE` nguyên tử có điều kiện trong `ShowtimeRepository`:
`UPDATE Showtime s SET s.availableSeats = s.availableSeats - :quantity WHERE s.id = :id AND s.availableSeats >= :quantity`.
Mỗi request chỉ được coi là giữ ghế khi câu lệnh trả về đúng 1 dòng; nếu trả về 0 dòng thì thực sự không còn đủ ghế và service ném `NotEnoughSeatsException` (409 `NOT_ENOUGH_SEATS`).
Cách này để chính cơ sở dữ liệu kiểm tra và trừ ghế trong cùng một thao tác, nên hai transaction không thể cùng đọc một số ghế rồi cùng trừ (không có khe hở read-modify-write).
Tôi kiểm chứng bằng test `datVeDongThoi_khongBanVuot`: 20 luồng cùng đặt 1 ghế vào suất còn 5 ghế, kết quả đúng 5 vé CONFIRMED, `availableSeats = 0` và bất biến `ghế ban đầu = ghế còn lại + vé đã bán` luôn đúng.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ việc trừ ghế, gọi `PaymentGateway.charge(...)` và lưu vé nằm trong một phương thức `@Transactional`.
Khi cổng thanh toán ném `PaymentFailedException`, exception lan ra khỏi service nên Spring rollback cả transaction: phần trừ ghế được hoàn lại và không có bản ghi booking CONFIRMED nào được lưu.
`GlobalExceptionHandler` bắt `PaymentFailedException` trả 402 `PAYMENT_FAILED`.
Tôi kiểm chứng bằng test `thanhToanLoi_tra402_vaHoanTacDuLieu` (đặt 10 vé giá 200.000 vượt hạn mức 1.000.000): nhận 402, số ghế vẫn 10 và không có vé CONFIRMED.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

**ShowtimeApiTest**
- `laySuatChieuTraVe200DayDuTruong`: GET /api/showtimes/1 trả 200, đủ 6 trường, đúng giá trị và định dạng `startTime`.
- `suatChieuKhongTonTai_tra404DungDinhDang`: id không tồn tại trả 404 NOT_FOUND đúng cấu trúc lỗi chung.

**CustomerApiTest**
- `taoKhachHopLe_tra201_vaMacDinhSTANDARD`: tạo khách trả 201, mặc định STANDARD, đọc lại được.
- `taoKhachGOLD_tra201`: tạo khách GOLD thành công.
- `duLieuSai_tra400_validationFailed_chiRaTruongSai`: fullName rỗng + email sai trả 400, details nêu đúng trường.
- `phoneSai_tra400`, `memberLevelSai_tra400`: kiểm tra quy tắc phone và memberLevel.
- `emailTrung_tra409_conflict`: tạo trùng email trả 409 CONFLICT.
- `khachKhongTonTai_tra404`: GET id không tồn tại trả 404.
- `danhSachPhanTrang_dungKhungPageResponse_vaSapXepTangDan`: phân trang đúng khung và id tăng dần.
- `trangVuotQua_tra200_contentRong`: trang vượt quá trả 200 với content rỗng.
- `pageAm_tra400`, `sizeNgoaiKhoang_tra400`, `thamSoKhongPhaiSo_tra400`: tham số sai trả 400 BAD_REQUEST.
- `jsonHong_tra400_khongPhai500`: body không phải JSON trả 400, không phải 500.

**BookingApiTest**
- `datVeHopLe_tra201_vaTruGhe`: đặt vé trả 201, đúng totalAmount, trừ ghế, có paymentRef.
- `khachGOLD_duocGiam10PhanTram`: khách GOLD được giảm 10%.
- `khongDuGhe_tra409_vaKhongDoiDuLieu`: không đủ ghế trả 409 NOT_ENOUGH_SEATS, không đổi dữ liệu.
- `thanhToanLoi_tra402_vaHoanTacDuLieu`: thanh toán lỗi trả 402 và hoàn tác ghế, không lưu vé.
- `khachKhongTonTai_tra404`, `suatChieuKhongTonTai_tra404`: tham chiếu không tồn tại trả 404.
- `quantitySai_tra400_validationFailed`: quantity ngoài 1..10 trả 400 VALIDATION_FAILED.
- `huyVe_traLaiGhe_vaChanHuyLanHai`: hủy vé trả ghế, hủy lần hai trả 409 INVALID_STATE.
- `datVeDongThoi_khongBanVuot`: 20 luồng tranh 5 ghế, không bán vượt, bất biến ghế đúng.
- `dongThoiLanThanhToanLoi_duLieuVanDung`: trộn request hợp lệ và request bị từ chối thanh toán, dữ liệu vẫn nhất quán.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Chống bán vượt ghế khi nhiều người đặt cùng lúc | Dùng `UPDATE ... WHERE available_seats >= :quantity` nguyên tử | Giữ. Tôi kiểm chứng bằng test 20 luồng và bất biến `ghế ban đầu = còn lại + đã bán` |
| 2 | Hoàn tác khi thanh toán lỗi | Đặt trừ ghế + thanh toán + lưu vé trong cùng `@Transactional`, để exception rollback | Giữ. Tôi bổ sung test thanh toán vượt hạn mức để xác nhận ghế được trả lại |
| 3 | Gợi ý dùng khóa bi quan `@Lock(PESSIMISTIC_WRITE)` | Khóa dòng showtime trước khi đọc/trừ ghế | Bỏ. Tôi chọn UPDATE nguyên tử vì ngắn gọn, ít rủi ro quên khóa và vẫn đúng khi chạy đồng thời |
