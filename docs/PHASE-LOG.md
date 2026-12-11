# Nhật ký theo vòng và pha — Android B2B

Trích 245/266 dòng từ `git log` của repo gốc (riêng tư). Đã ẩn tên khách hàng và lược các dòng về hạ tầng,
vận hành máy chủ và dữ liệu thật. Repo này chỉ có một commit vì lịch sử gốc chứa thông tin khách hàng.

Mỗi vòng đi qua các pha: **V** (yêu cầu, khoá phạm vi) → **I** (làm, tự dùng thử) → **P1** (sẵn sàng lên production)
→ **P2** (đưa lên, kiểm lại) → **R** (đóng sổ, quyết vòng sau). Vòng nhỏ có thể bỏ pha P.

| Ngày | Commit |
|---|---|
| 2026-09-29 | pha V vòng 1: intake tự soạn từ code web/BE, dịch context, kế hoạch 7 vòng, design system + prototype đã chốt |
| 2026-09-29 | đối chiếu web: S1 theo thứ tự ô của b2b.example.vn, ảnh tham chiếu web, vai picky so với web |
| 2026-09-30 | pha I vòng 1: khung android-b2b (Kotlin + Compose) — core/*, feature/home, app, 6 lệnh make |
| 2026-09-30 | make: target android-b2b chốt JDK 17 kể cả khi JAVA_HOME hệ thống là JDK khác |
| 2026-09-30 | dogfood pha I đợt 1: sửa màn trắng khi bấm dồn, ô nhập 44dp, skeleton giữ chiều cao, bóng/snackbar theo token |
| 2026-09-30 | dogfood đợt 2 (rushed): BACK đóng drawer, chặn chạm dồn/khi drawer đang trượt, nháp hồ sơ sống qua process death, singleTask |
| 2026-09-30 | dogfood đợt 2 (mobile): phím Next/Done giữ hành vi mặc định, ẩn ☰ khi drawer cố định, lưới lối tắt 2 cột khi hẹp, placeholder ngắn |
| 2026-09-30 | pha I vòng 1 xong: gate I 5/5, dogfood 2 đợt × 3 vai; AC-4 còn đối chiếu 3 vai với web; chuyển sang R |
| 2026-09-30 | chốt vòng 1 |
| 2026-09-30 | STATE: blocker đăng nhập đã gỡ |
| 2026-09-30 | đóng vòng 1, mở vòng 2 |
| 2026-09-30 | STATE/ROADMAP: ghi rõ vòng 1 đã đóng, sửa dòng 'Pha vòng này' còn trỏ l1 |
| 2026-09-30 | pha V vòng 2 xong: 7 AC tìm vé, prototype S8–S14, gate V 21/21, khoá scope |
| 2026-09-30 | vòng 2 pha I: feature/flightsearch + flightinfo — form tìm vé thật, S8–S14, poll kết quả, lọc, khứ hồi, điều kiện vé, lịch bay, trạng thái chuyến |
| 2026-09-30 | vòng 2 pha I: sửa sau tự dùng — giá trọn cặp khứ hồi, hành lý 0N, dòng trạng thái, ẩn bàn phím; ROADMAP/STATE |
| 2026-09-30 | dogfood vòng 2 đợt 1: sửa 18 phát hiện edge/newbie/picky (thử lại đổi ngày, khuôn lỗi/rỗng, màu nhấn, lịch tiếng Việt, nhãn sân bay, giá cả đoàn…) |
| 2026-09-30 | dogfood vòng 2 (rushed): giá chiều về theo giá riêng khi có, nháp bộ lọc qua xoay màn, drawer không kẹt khi chạm dồn, dòng đếm theo bộ lọc |
| 2026-09-30 | dogfood vòng 2 (breaker): S14 lọc ký tự khi gõ, báo rõ mã hãng có số, xoá kết quả cũ; lỗi điểm đi/đến hiện cạnh ô sân bay |
| 2026-09-30 | dogfood vòng 2 đợt 2: sửa phát hiện rushed/breaker/mobile — màn ngang điện thoại, ô bị cắt, thẻ chuyến gọn, lọc, S14 |
| 2026-09-30 | STATE: pha I vòng 2 xong, gate I 5/5 |
| 2026-09-30 | chốt vòng 2 |
| 2026-09-30 | đóng vòng 2, mở vòng 3 |
| 2026-09-30 | STATE: dòng 'Pha vòng này' trỏ l3 |
| 2026-09-30 | phiên bản 0.2.0-l2 (bản debug cuối vòng 2) |
| 2026-09-30 | checklist lên Google Play + link từ backlog ROADMAP |
| 2026-09-30 | pha V vòng 3: khoá scope đặt và thanh toán (8 AC, S15–S20) |
| 2026-09-30 | vòng 3 pha I: feature booking / payment / ticket (S15–S20), component C18–C22, nối route đặt vé |
| 2026-09-30 | vòng 3 pha I: unit test đặt vé, thanh toán (server giả), e-ticket |
| 2026-09-30 | DECISIONS + ARCHITECTURE: index khách chạy, FeeType VCVN, số tiền QR, PNR, WebView S17 |
| 2026-09-30 | dogfood vòng 3 (meta): sửa crash async + khuôn 403 S15/S16/S18, ô ngày mặt nạ dd/mm/yyyy, nhãn InfoRow, ngày S16 cùng kiểu S18, câu voucher, server giả localhost |
| 2026-09-30 | S15/S18: thời lượng chẵn giờ hiện '2g' (dogfood vòng 3) |
| 2026-09-30 | tài liệu vòng 3 pha I: DECISIONS server giả + 403 tại chỗ, ROADMAP AC ◐, STATE blocker |
| 2026-10-01 | dogfood vòng 3 (edge): S16 đọc lại đơn khi quay lại + trước khi gửi, lỗi gửi sát thanh đáy, nút 'Thử lại' khi chưa rõ đơn, S18 giữ dữ liệu khi tải lại lỗi, tổng khi hết hạn |
| 2026-10-01 | make dev: làm sạch core:network trước khi cài (API_BASE_URL bị inline) |
| 2026-10-01 | dogfood vòng 3 (newbie): SĐT bỏ số 0 đầu, nhãn giấy tờ trẻ em/em bé + 'Hộ chiếu', S18 nói rõ đã trả chưa xuất vé + hotline, S20 điền sẵn email liên hệ + nút Tải lại + câu gửi tới đâu, tự cuộn tới QR, 'Hạng E' |
| 2026-10-01 | dogfood vòng 3 (picky): dòng Số dư bị khoá không được chọn/mở, viền C20 dùng --color-border, giữ phương thức khi đổi tiền tệ, lỗi tấm S20 dưới ô, nút QR khoá khi đã trả, cổng thanh toán thất bại báo sát thanh đáy |
| 2026-10-01 | STATE: phát hiện dogfood vòng 3 đợt 1 |
| 2026-10-01 | dogfood vòng 3 (rushed): giữ khoá nút sau khi tạo đơn (chạm dồn từng ra 2 đơn), ‹/BACK từ S15 mang khách + liên hệ về S10 |
| 2026-10-01 | server giả: vai STAFF (không FLIGHT_BOOKING.Add, không FLIGHT_TICKET) để thử ô ✗ |
| 2026-10-01 | STATE: phát hiện dogfood vòng 3 (rushed) |
| 2026-10-01 | dogfood vòng 3 (breaker): ngày sinh STRICT (31/02 không tự lùi 28/02), SĐT 9–10 số, câu lỗi ngày sinh nói khoảng hợp lệ, MST VN 10 số, giới hạn ô hoá đơn, chạm dòng Số dư bị khoá giữ lựa chọn |
| 2026-10-01 | DECISIONS + STATE: kết quả vai breaker vòng 3 |
| 2026-10-01 | dogfood vòng 3 (mobile): tấm trượt theo bàn phím, nút thanh đáy / S20 không xuống dòng, thanh bước cuộn ngang, snackbar sao chép rõ; STATE |
| 2026-10-01 | STATE: pha I vòng 3 xong — gate I, dogfood 2 đợt × 3 vai trên server giả |
| 2026-10-01 | phiên bản 0.3.0-l3 (bản debug cuối vòng 3) |
| 2026-10-01 | chốt vòng 3 |
| 2026-10-01 | đóng vòng 3, mở vòng 4 |
| 2026-10-01 | STATE: dòng 'Pha vòng này' trỏ l4 |
| 2026-10-01 | pha V vòng 4: khoá scope đơn hàng (6 AC, S21–S26), đổi chuyến sang backlog |
| 2026-10-01 | vòng 4 pha I: feature/order — S21 danh sách đơn, S22 chi tiết + xuất vé + lấy lại PNR, S24/S25 quản lý đặt chỗ, S26 đặt chỗ của tôi; nối drawer, unit test |
| 2026-10-01 | dogfood vòng 4 (meta): server giả thêm đơn hàng / đặt chỗ / xuất vé; S22 ẩn hạn thanh toán khi đơn đã có giao dịch |
| 2026-10-01 | dogfood vòng 4 đợt 1 (edge/newbie/picky): tìm 'DH…', S16 ‹ về S22, gợi ý thiếu quyền, dải chờ xuất vé biến thể thông tin, câu guard có giờ mở lại, rỗng kéo được, lỗi tấm ngày đúng ô, S24 chip ngày lên đầu; server giả dữ liệu nhất quán |
| 2026-10-01 | dogfood vòng 4 (rushed): IssueGuard lưu đĩa + tự theo dõi khi vào lại, S16 giữ khoá tới khi chuyển màn (regression vòng 3), chặn chạm dồn Lấy lại PNR, Back đóng drawer trước, S21 nhắc khoảng ngày; server giả có vé cho đơn seed |
| 2026-10-01 | tài liệu: IssueGuard lưu đĩa (ARCHITECTURE §6, sổ hợp đồng 1f) |
| 2026-10-01 | dogfood vòng 4 (breaker): ẩn câu mở khoá với người không có quyền xuất, 403 không có Thử lại / ẩn nút Xuất vé, mã đơn S24 tối đa 9 số + câu rỗng theo mã đơn, gợi ý tìm ≥ 2 ký tự |
| 2026-10-01 | chốt vòng 4: pha I xong — gate I, dogfood 2 đợt × 3 vai trên server giả; S24 hàng chặng không gãy dòng; STATE / ROADMAP / CAPABILITIES-MAP |
| 2026-10-01 | STATE: pha R vòng 4 (V, I — không có E, R chỉ sổ sách) |
| 2026-10-01 | đóng vòng 4, mở vòng 5 |
| 2026-10-01 | pha V vòng 5: rà kế hoạch W5 (khách hàng + tài chính), 16 AC, Authority chốt 4 điểm qua chat; ARCHITECTURE §5–§7 thêm 9 contract + model + luồng vòng 5; prototype S27–S51 + C23–C25; scope khoá |
| 2026-10-01 | pha I vòng 5: challenge PASS; core thêm C23–C25 + khuôn danh sách + Loadable/WriteResult; khung 3 module customer/finance/paymentconfig; server giả móc vòng 5 (vai ADMIN/AGENT/STAFF) |
| 2026-10-01 | pha I vòng 5: S27–S51 — feature customer / finance (ncc, fund, f2) / paymentconfig; 12 mục drawer sang màn thật; server giả vòng 5 (customers, ncc, f2, payconf); make check xanh, unit test xanh |
| 2026-10-01 | S33: ô số tiền gợi ý 'Nhập số tiền' thay vì '0' (meta tự dùng) |
| 2026-10-01 | dogfood vòng 5 đợt 1 (edge, newbie): lưu timeout báo 'chưa rõ' (hết trùng khách); QR nạp quỹ sống qua kill app (lưu đĩa); hỏi 'Bỏ thay đổi?' ở S38/S42/S47; drawer mở từ Trang chủ không chồng màn; cất bàn phím khi đổi màn; danh sách F2 về đầu sau tải lại; ô thống kê lỗi hiện '—'; khuôn rỗng một nút; huy hiệu huỷ/thất bại dạng cảnh báo |
| 2026-10-01 | dogfood vòng 5 picky: S47 chọn ảnh luôn lỗi (decodeStream inJustDecodeBounds trả null); S46 công tắc timeout đọc lại danh sách; huy hiệu Chờ / Chưa thanh toán dạng cảnh báo thống nhất |
| 2026-10-01 | pha V vòng 6 (nháp draft/v-l6): rà kế hoạch W6, 13 AC quản trị và cài đặt, CAP-SET-04 rời vòng; Authority chốt 4 điểm qua chat; ARCHITECTURE §5–§7 thêm 7 contract + model + luồng vòng 6; DESIGN-SYSTEM C26–C27; prototype S52–S70; challenge PASS; scope khoá |
| 2026-10-01 | dogfood vòng 5 đợt 2 (rushed, breaker, mobile): khoá nút gửi tới khi rời màn (S42 chạm dồn tạo 2 phiếu, S29, S38); tấm S32 hỏi 'Bỏ thay đổi?'; đọc lại phiếu F2 trước khi xoá (chặn xoá phiếu vừa duyệt); S38 SĐT chỉ số; ô thống kê ẩn khi xoay ngang / bàn phím mở (danh sách trắng); tên dòng không bị huy hiệu cắt; số TK S33 không bẻ dòng; QR co theo màn ngang; ROADMAP vòng 5 ◐ + backlog |
| 2026-10-01 | chốt vòng 5: pha R (không có E — sổ sách); ROADMAP §1 / CAPABILITIES-MAP vòng 5 xong (◐ dữ liệu thật); gấp DECISIONS vòng 1–3, challenge log cũ, dogfood đã xử vào archive/ledger |
| 2026-10-01 | đóng vòng 5, mở vòng 6 |
| 2026-10-01 | STATE: dòng Pha vòng này trỏ vòng 6 |
| 2026-10-01 | merge draft/v-l6: pha V vòng 6 — 13 AC quản trị và cài đặt, CAP-SET-04 rời vòng, 4 điểm Authority chốt qua chat, ARCHITECTURE/DESIGN-SYSTEM/PROTOTYPE S52–S70, challenge PASS, scope khoá; giữ mốc (vòng 6) của repeat.py, sổ EXPERIMENTS-v6 scaffold |
| 2026-10-01 | phiên bản 0.5.0-l5 (versionCode 5) — APK debug cuối vòng 5 |
| 2026-10-01 | pha I vòng 6: challenge (FAIL → quyết mặc định 9 ô quyền khi tạo, câu thay PASS); server giả vòng 6 — tài khoản / nhóm / ma trận / đăng nhập tài khoản vừa tạo, chính sách giá, mẫu vé / email / mail server |
| 2026-10-01 | feature/docs: S68 hướng dẫn sử dụng, S69 thông tin liên hệ, tấm S70 góp ý & báo lỗi (AC-12, AC-13) |
| 2026-10-01 | feature/settings: S60–S62 chính sách giá + rules, S63 mẫu vé, S64 xem trước WebView, S65 tấm khối, S66 email mẫu, S67 mail server (AC-7..AC-11); nối accountadmin / settings / docs vào drawer (10 mục + Góp ý & Báo lỗi, bỏ Tổng quan); DECISIONS / ARCHITECTURE khớp code |
| 2026-10-01 | S64: WebView xem trước clipToBounds (vẽ tràn đè thanh tiêu đề — dogfood meta vòng 6), tạo lại khi đổi HTML |
| 2026-10-01 | dogfood vòng 6 đợt 1: kéo tải lại lỗi có dải báo (S52 / S57 / S60), timeout tạo tài khoản chỉ bước tiếp, lỗi xoá lên snackbar, S56 rỗng theo khuôn §5, S59 dấu chưa lưu + lề 16dp + skeleton đúng chiều cao + lý do nhóm hệ thống, xoá câu "Chưa rõ" sau tải lại, bỏ lặp chữ khuôn lỗi, S61 lối về danh sách, S64 email có tên mẫu |
| 2026-10-01 | kế hoạch vòng: chèn vòng 7 cải thiện UI (nợ dogfood + so khớp web, CAP-UX-01/02), release dời sang vòng 8 — Authority chốt qua chat |
| 2026-10-01 | dogfood vòng 6 đợt 2 (rushed): TapGuard chặn chạm dồn sau khi lưu xong (S63 / S66 / S67 từng gửi 2 lệnh) và chạm xuyên sau khi đóng tấm (S62 → Lưu chính sách, S55 → Xóa tài khoản, S52 → Tạo); mail server tự cấu hình bắt Host + Email; tấm S58 hỏi Bỏ thay đổi khi vuốt đóng |
| 2026-10-01 | chốt pha I vòng 6: gate I, dogfood meta + 2 đợt × 3 vai trên server giả (2 tiêu chí W6 PASS, 66/66 ô ✗ chặn đúng); STATE phát hiện / blocker đọc production, ROADMAP 13 AC ◐ |
| 2026-10-01 | chốt vòng 6: pha R (không có E — sổ sách); ROADMAP §1 / CAPABILITIES-MAP vòng 6 xong (◐ dữ liệu thật); gấp DECISIONS vòng 4, blocker / dogfood đã xử, sổ EXPERIMENTS vòng 1–4 vào archive/ledger |
| 2026-10-01 | đóng vòng 6, mở vòng 7 |
| 2026-10-01 | STATE: dòng Pha vòng này trỏ vòng 7 |
| 2026-10-01 | pha V vòng 7 (cải thiện UI) — scope khoá: rà lại kế hoạch l7, 8 AC (6 nhóm nợ dogfood + so khớp web S1–S70 + sổ nợ), CAPABILITIES-MAP / ROADMAP §1–§2, 6 DECISIONS, challenge V PASS, STATE pha I |
| 2026-10-01 | vòng 7: so khớp web §1–§4 (WEB-PARITY.md), thêm 5 token màu trạng thái + C16 năm biến thể (Authority chốt qua chat), 2 DECISIONS lệch có chủ ý / sửa theo web |
| 2026-10-01 | vòng 7 nền chung: icon Material, 5 token trạng thái + huy hiệu 5 màu, một nền mờ, hộp xác nhận danger / Hủy viền, ô tìm có ×, tấm trượt không tràn / không co khi ngang, lỗi mạng tách chưa-gửi / có-thể-đã-gửi, locale vi |
| 2026-10-01 | vòng 7 nền chung: ktlint, đổi tên TagKind.kt |
| 2026-10-01 | vòng 7 AC-4: số tiền VND dùng dấu cách không ngắt trước "đ" |
| 2026-10-01 | vòng 7: Glossary + InfoHint (chú giải thuật ngữ, AC-6), brief chung cho 5 nhóm màn |
| 2026-10-01 | vòng 7: Glossary ktlint |
| 2026-10-01 | vòng 7 nhóm shell: icon drawer / lối tắt, khuôn chỉ có trên web, BACK đóng drawer trước, snackbar trên thanh đáy, form S1/S2/S5/S6 nút ghim đáy, bảng so khớp + sổ nợ |
| 2026-10-01 | ROADMAP §3: Về chúng tôi trên web trống, hỏi Authority ở vòng 8 |
| 2026-10-01 | vòng 7 nhóm booking (1/2): S3–S15, S18–S19 — bàn phím, sắp xếp ghim, thanh Tiếp tục đáy, tấm lọc mở tức thì, huy hiệu 5 màu, lỗi mạng / máy chủ tách |
| 2026-10-01 | vòng 7 order-customer: S21–S32 đầu danh sách cuộn cùng, huy hiệu 5 màu theo bảng web, lỗi 5xx không nói kiểm tra mạng, hộp xóa danger, chú giải ⓘ, đơn quá hạn không mời thanh toán |
| 2026-10-01 | vòng 7 settings: chính sách giá / mẫu vé / email / mail server — huy hiệu, hộp xác nhận danger, form cuộn khi ngang, lỗi tại ô, dấu cuộn hàng chip + ô màu, ô nhiều dòng S65, skeleton S64, tên mẫu trong lịch sử |
| 2026-10-01 | vòng 7 finance + paymentconfig: huy hiệu 5 màu, đầu danh sách cuộn khi ngang, QR theo cạnh ngắn, nút Tạo QR ở thanh đáy, Bỏ thay đổi? cho S45/S49, hộp xóa đỏ, ngày dd/MM/yyyy, ⓘ thuật ngữ, lỗi 5xx tách khỏi mạng |
| 2026-10-01 | vòng 7 docs: S68 chỉ đường theo menu của app + mục 7 Thuật ngữ thường gặp (ô tìm tìm cả mục này), icon mở / thu gọn |
| 2026-10-01 | vòng 7 order-customer: bảng so khớp S21–S32, sổ nợ, S25 SĐT / email chạm được, giới hạn năm tấm Ngày đặt, DECISIONS |
| 2026-10-01 | vòng 7 nhóm booking (2/2): S16–S17, S20 — thanh bước cuộn cùng form, QR theo cạnh ngắn, đếm ngược nhấn mạnh, skeleton cổng thanh toán / vé, lỗi ghi NotSent / Unknown đúng loại, huy hiệu trạng thái |
| 2026-10-01 | vòng 7 admin-settings: bảng so khớp S52–S70, sổ nợ, DECISIONS (cặp chữ trạng thái, không tự điền quyền theo nhóm, chỉ đường S68, helper feature) |
| 2026-10-01 | vòng 7 finance + paymentconfig: nhãn theo web (S35 S38 S41 S45 S47 S50 S51), bảng so khớp + sổ nợ finance |
| 2026-10-01 | vòng 7: chép 4 dòng DECISIONS nhóm finance |
| 2026-10-01 | vòng 7 nhóm booking: bảng so khớp web S3–S20, sổ nợ, DECISIONS, S13 / S14 tự cuộn tới kết quả |
| 2026-10-01 | vòng 7: gộp 5 nhóm màn, nối onBookTicket / onSearchFlights / onOpenPnr / onOpenOrder, core: NBSP ngoại tệ, EmptyPanel Primary, Tổng text-sm, placeholder ellipsis, Glossary 23K / Được phép xuất / Đã TT |
| 2026-10-01 | vòng 7: sửa NccTest theo NBSP ngoại tệ |
| 2026-10-01 | vòng 7: ghép WEB-PARITY §5 (70 màn) + §6 sổ nợ, STATE trỏ về §6, PRD AC-2 sửa S39→S33 |
| 2026-10-02 | vòng 7: theo web hoàn toàn — màu, cỡ chữ 14/16, ô nhập 50 bo 10, nút 48; S21 tải lại khi xoá từ khoá lúc danh sách rỗng |
| 2026-10-02 | vòng 7 dogfood đợt 1: Hủy hộp xác nhận chữ chính, nền mờ phủ thanh điều hướng, mục drawer cao 48, nhãn ảnh / loại tài khoản 14 đậm, chip mặc định S21 |
| 2026-10-02 | vòng 7: báo cáo test ngoài (APK l5) gộp vào vòng 7 — sổ nợ WEB-PARITY §6 nhóm báo-cáo-test, DECISIONS, ROADMAP §3 nhóm B/C, STATE |
| 2026-10-02 | vòng 7: ẩn thanh nút đáy khi màn thấp + bàn phím mở (S15 ngang) |
| 2026-10-02 | chốt pha I vòng 7: gate I 5/5, dogfood meta + 2 đợt × 3 vai (15/15 ô ✗, W6 đạt, hồi quy sạch), STATE phát hiện, ROADMAP AC, sửa tay cầm tấm / mờ mép ô thống kê |
| 2026-10-02 | dogfood lần 2 (picky): nhãn nhóm chip 14 đậm, Hủy chữ chính mọi nút viền, Giá tốt nhất cùng nhóm info |
| 2026-10-02 | STATE: phát hiện dogfood lần 2 |
| 2026-10-02 | vòng 7: thương hiệu theo web (thanh tiêu đề primary + logo, drawer nền sidebar, icon Lucide, thanh trạng thái) nhưng giữ bản sắc native |
| 2026-10-02 | vòng 7: so web thật nhóm S1–S20 (9/20 trực tiếp, 11 qua mã nguồn) và sửa nhãn, thứ tự bộ lọc, chữ kết quả, placeholder đăng nhập, nhãn hồ sơ |
| 2026-10-02 | vòng 7: so web nhóm S33–S51 (15 màn mở trên web mobile 375px; nhãn tấm chi tiết, placeholder form, chip số nhanh S33, tiêu đề S46 / S48) |
| 2026-10-02 | vòng 7: so web nhóm S52–S70 (9 màn trên web mobile 375px; caption công tắc theo web, nhãn cột chính sách giá, lịch sử, placeholder tấm sửa khối) |
| 2026-10-02 | vòng 7 nhóm 1 sâu (B): S3 form, S8–S14 dựng lại theo UI web mobile (form tìm vé, chọn sân bay, số khách, kết quả, bộ lọc, chi tiết chuyến, lịch bay, trạng thái chuyến) |
| 2026-10-02 | vòng 7 nhóm 1 sâu (C): S15–S20 dựng lại theo mã nguồn web mobile (hành khách, thanh toán, xác nhận, hóa đơn, nút vé điện tử) |
| 2026-10-02 | vòng 7: nhúng font Inter (biến thiên, SIL OFL) vào theme |
| 2026-10-02 | vòng 7: dogfood nhóm 1 (picky đo vs web mobile), tiêu đề S6 theo web, STATE ghi lệch còn lại |
| 2026-10-02 | vòng 7: chip sân bay đang chọn (S8), tấm số khách và bộ lọc sát web (S9, S11) |
| 2026-10-02 | chốt vòng 7: pha R (không E), phiên bản 0.7.0-l7, CAPABILITIES-MAP, DECISIONS |
| 2026-10-02 | đóng vòng 7, mở vòng 8 |
| 2026-10-02 | vệ sinh tài liệu vòng 8 — gấp 96 dòng vào archive/ledger/ (DECISIONS vòng 1–6, challenge, blocker, phát hiện dogfood đã xử, sổ EXPERIMENTS v5–v6) |
| 2026-10-02 | sửa lỗi không chạm được ô / nút đăng nhập trên máy thật: lớp chặn chạm là anh em phía sau, không bao quanh nội dung; APK 0.7.0-l7 build lại |
| 2026-10-02 | dogfood đơn production (dải ngày thật): S28 dùng Id làm mã đơn, S25 không ghi Đã xuất cho booking hủy, S22 WayType 0 = Chiều đi; STATE ghi phát hiện; APK build lại |
| 2026-10-02 | pha V vòng 8 — Authority chèn vòng trả nợ dogfood, release dời vòng 9; 10 AC (CAP-DF-01/02); 5 token màu đậm nhẹ cho AA; scope khoá |
| 2026-10-02 | vòng 8 AC-1: S22 giá / tiền tệ / hành lý / mặt booking / đối tác theo booking-management như web, banner S23 chỉ báo khi lịch bay đổi; áp 5 token màu đậm nhẹ cho AA |
| 2026-10-02 | vòng 8 AC-2/AC-3: báo mất mạng ngay, tiêu đề 'Không có kết nối mạng' chung, nháp S15 lưu đĩa + hỏi tiếp tục, 403 đầy đủ ở S15, xác nhận đăng xuất, ngày S11 ngang; ngang 360dp: nút Thêm nổi, S28 nút dời cuối danh sách, S15 ẩn tiêu đề khi có bàn phím |
| 2026-10-02 | vòng 8: DECISIONS + ARCHITECTURE khớp code (nháp S15 SharedPreferences, OfflineInterceptor, giá S22 theo booking), S64 câu báo thiếu bản xem trước, appIdSuffix cho bản server giả, test OfflineInterceptor |
| 2026-10-02 | vòng 8 AC-4: chữ, chip, ⓘ nhỏ lẻ đồng nhất |
| 2026-10-02 | vòng 8 AC-4: chip Mặc định S21 sáng khi đang ở bộ lọc mặc định |
| 2026-10-02 | vòng 8 dogfood đợt 1: AA nốt cho placeholder / viền / lỗi / liên kết ở S1, S5–S6, S15–S16; S22 giải thích đơn chưa giữ được chỗ; khuôn mất mạng S27 / S52 có mô tả; đóng sổ nợ WEB-PARITY §6 và STATE §Phát hiện |
| 2026-10-02 | vòng 8: drawer đóng khi đổi màn (chạm nhanh hai mục), ROADMAP §2 kết quả AC |
| 2026-10-02 | vòng 8 AC-3: dòng S52 / S21 gọn khi ngang, logo drawer thu nhỏ khi màn thấp, lịch dạng nhập khi ngang; ROADMAP §2 AC-3 |
| 2026-10-02 | vòng 8: tick gate I |
| 2026-10-02 | chốt vòng 8 |
| 2026-10-02 | đóng vòng 8, mở vòng 9 |
| 2026-10-02 | phiên bản 0.8.0-l8 (versionCode 8) |
| 2026-10-02 | chốt vòng 9: soi UI S21–S70 với web thật (CAP-UX-03), release dời sang vòng 10 |
| 2026-10-02 | vòng 9: challenge pha I |
| 2026-10-02 | vòng 9: soi S21–S35 với web thật, căn dòng nhãn có ⓘ ở chi tiết đơn |
| 2026-10-02 | vòng 9: rút gọn phạm vi soi live còn ~20 màn cốt lõi |
| 2026-10-02 | vòng 9: soi lại S22–S28 với web live, bổ sung thông tin booking S25, màu ô thống kê khách, vùng chạm 48dp |
| 2026-10-02 | vòng 9: khôi phục bảng §5 S22–S28 bị ghi đè nhầm khi điền §7 |
| 2026-10-02 | vòng 9: xử lý trạng thái giữ chỗ sau create-order (HoldStatus, isSeatHeld, S18 tải lại chờ giữ chỗ) |
| 2026-10-02 | vòng 9: S46/S50 tô màu số ô thống kê và huy hiệu kiểu phương thức theo web |
| 2026-10-02 | vòng 9: ghi kết quả soi S33–S51 (S36, S37, S44, S46–S48, S50) vào WEB-PARITY §7 |
| 2026-10-02 | vòng 9: avatar tài khoản lấy chữ đầu họ tên như web (S52–S54) |
| 2026-10-02 | vòng 9: ghi kết quả soi S52–S70 (S52, S53, S54, S59, S68 live) vào WEB-PARITY §7 |
| 2026-10-02 | vòng 9: rút dogfood còn 1 đợt 3 vai |
| 2026-10-02 | vòng 9: huy hiệu trung tính chữ text trên nền skeleton đạt AA (3.86 → 8.6:1) |
| 2026-10-02 | vòng 9: vùng chạm ≥48dp cho mục drawer, nút ⓘ, nút ☰/‹ và ô tick ma trận S59 |
| 2026-10-02 | vòng 9: tô màu số ô thống kê S30/S31/S35/S36; gợi ý số tiền tối thiểu S33 trung tính khi chưa sai |
| 2026-10-02 | vòng 9: SĐT liên hệ S22 nối liền mã vùng như web (+ test) |
| 2026-10-02 | vòng 9: DESIGN-SYSTEM cặp tương phản trung tính, vùng chạm 48dp, khuôn lỗi mạng; ghi DECISIONS pha I |
| 2026-10-02 | vòng 9: ghi quyết định múi giờ giờ BE |
| 2026-10-02 | vòng 9: bỏ vai rushed khỏi dogfood |
| 2026-10-02 | vòng 9: sửa core theo dogfood mobile — câu lỗi S33 không bị thanh nút che, nút cao theo chữ, chip khung chạm 48dp |
| 2026-10-02 | vòng 9: S22/S25 nhãn 'Email' không bị bẻ chữ (LinkValueRow); S26 số hiệu chuyến luôn thấy đủ |
| 2026-10-02 | vòng 9: drawer màn thấp — hồ sơ và Đăng xuất nằm cuối vùng cuộn |
| 2026-10-02 | vòng 9: tick gate I, ghi kết quả dogfood |
| 2026-10-03 | chốt vòng 9 |
| 2026-10-03 | bỏ qua build-out/ (APK dùng thử nội bộ) |
| 2026-10-03 | đóng vòng 9, mở vòng 10 |
| 2026-10-03 | phiên bản 0.9.0-l9 (versionCode 9) |
| 2026-10-03 | vòng 10: avatar trang chủ sát lề phải (AppTopBar có logo) |
| 2026-10-03 | vòng 10: Authority yêu cầu ô ngày chọn bằng lịch native (tu-chat-2026-10-03) |
| 2026-10-03 | chốt vòng 10: ô ngày chọn lịch native + làm đẹp UI 30 màn còn lại theo web mobile (CAP-UX-04/05), release dời sang vòng 11 |
| 2026-10-03 | vòng 10 AC-1: ô ngày chọn bằng lịch native (AppDateField C28, WbDateField S15), tấm khoảng ngày chọn hai đầu bằng lịch, gỡ DateMaskTransformation |
| 2026-10-03 | vòng 10 AC-2 (khuôn chung): lưới ô thống kê có icon, nhãn in hoa, FieldPair, InfoCard, ColorPill, NoteBox, nút Hủy ở ActionBar, LabelValue căn trái, thêm icon Lucide |
| 2026-10-03 | vòng 10 AC-2/3/4: S29 form (nhãn in hoa, hai ô một hàng, chip loại có icon, nút Hủy), S30/S31 (huy hiệu màu nhóm, thẻ thông tin, ô ghi chú, avatar), S38/S42 form, ô chọn có mũi tên |
| 2026-10-03 | vòng 10 AC-2: nhãn in hoa mặc định cho màn quản trị, InfoCard cho chi tiết / cấu hình, AdminSectionTitle, SentenceLabels cho S33/S47 |
| 2026-10-03 | vòng 10: ô thống kê bố cục icon trái gọn, nút thêm viền nét đứt, tinh chỉnh khuôn |
| 2026-10-03 | vòng 10: DESIGN-SYSTEM C23 + C29–C36, DECISIONS bộ khuôn quản trị |
| 2026-10-03 | vòng 10: challenge pha I (AC-1) |
| 2026-10-03 | vòng 10: test nháp ngày ddMMyyyy với ô chọn lịch |
| 2026-10-04 | vòng 10: sửa theo dogfood picky (nhãn chip ngày gọn, lỗi theo ô, cuộn tới lỗi, S41 thẻ có đầu, chip loại xếp dọc khi chữ lớn) |
| 2026-10-04 | vòng 10: sửa dogfood picky đợt 2 — đầu danh sách cuộn cùng danh sách, thẻ có đầu S51/S63/S66, lịch chặn ngày S61/S62, đầu mục đánh số S62 |
| 2026-10-04 | vòng 10: tài liệu khớp code (S43 không có lọc ngày), DECISIONS sửa theo picky |
| 2026-10-04 | vòng 10: ô chọn màu một kiểu, nhịp S57 / S69 |
| 2026-10-04 | vòng 10: sửa theo dogfood mobile — Back tấm trượt do chủ tấm quyết, ô phí đ không đảo số, lịch dựng lại khi xoay, ô thống kê tự hạ cỡ số, FieldPair xếp dọc dưới 400dp |
| 2026-10-04 | vòng 10: cập nhật test lỗi theo ô S38 |
| 2026-10-04 | vòng 10: WEB-PARITY §8 đủ 30 màn × 6 chiều + §8.3 dogfood, ROADMAP §2 / §3 |
| 2026-10-04 | vòng 10: tick gate I, ghi kết quả dogfood |
| 2026-10-04 | chốt vòng 10 |
| 2026-10-04 | đóng vòng 10, mở vòng 11 |
| 2026-10-04 | STATE: pha vòng 11 theo l11/_PROPOSAL.md |
| 2026-10-04 | chốt vòng 11: sửa lỗi QC báo cáo v0.9.0-l9 + logo ngân hàng / hãng bay + nợ dogfood vòng 10 (CAP-QC-01/02, CAP-DF-03), release dời sang vòng 12 |
| 2026-10-04 | vòng 11 AC-1, AC-2: đọc số tiền chuỗi BE dùng chung (Money.parse), logo ngân hàng + hãng bay bằng RemoteLogo (Coil, client không cookie) |
| 2026-10-04 | vòng 11 AC-3..AC-8: bộ lọc tìm vé giữ khi chọn chuyến, thẻ chuyến hai hàng ở màn hẹp, nhãn đăng nhập, trần nạp quỹ, Xóa bộ lọc, vùng cắt xoay ngang |
| 2026-10-04 | vòng 11: sửa theo dogfood picky (dòng tóm tắt tuyến xuống dòng ở chữ lớn, tab chặng gọn, cột họ tên S16 không dính cột giấy tờ) |
| 2026-10-04 | vòng 11: sửa theo dogfood mobile (đồng hồ S16, thẻ chuyến chữ 1.5, badge bắt buộc, bảng hành khách dọc ở màn hẹp, giá phương thức, ô thống kê) |
| 2026-10-04 | đóng pha I vòng 11: sổ QC đủ kết luận, dogfood meta + picky + mobile + edge, tài liệu theo code; logo chỉ đệm ảnh thật |
| 2026-10-04 | chốt vòng 11 |
| 2026-10-04 | bản debug 0.11.0-l11 (vòng 11) |
| 2026-10-04 | đóng vòng 11, mở vòng 12 |
| 2026-10-04 | chốt vòng 12: xử bug tồn sau vòng 11 + đọc production + tương phản AA (CAP-DF-04, CAP-UX-06), release dời sang vòng 13 |
| 2026-10-04 | vòng 12: tương phản AA (token cam, warning/success/danger, drawer, thanh kéo), Xóa bộ lọc S24/S27/S68, Topup quỹ ở lịch sử rỗng, loại vé ở tóm tắt, số hiệu liên danh xuống dòng |
| 2026-10-04 | vòng 12: khuôn rỗng icon, làm mới lỗi báo, Back đăng nhập, câu lỗi QR, ô nhập 50dp S15 + xếp dọc ở màn hẹp, đổi ngày báo đặt lại bộ lọc |
| 2026-10-04 | vòng 12: ô tiền S61 có dấu chấm nghìn (ThousandsTransformation dùng chung) |
| 2026-10-04 | vòng 12 AC-5: gradient phủ vùng cắt, menu ghim Đăng xuất khi ngang, đầu kết quả cuộn, chọn điểm ẩn tiêu đề khi có bàn phím, nút nổi không che dòng cuối |
| 2026-10-04 | vòng 12 AC-4: hộp xác nhận xếp dọc khi hẹp, nhãn menu xuống dòng |
| 2026-10-04 | vòng 12: design system + prototype token cam, challenge pha I |
| 2026-10-04 | vòng 12: sửa theo dogfood picky (nền mục menu đang chọn, Xóa bộ lọc ở đặt chỗ, dải gradient không bị màn cũ dọn đè) |
| 2026-10-04 | vòng 12: sửa theo dogfood mobile (dòng phương thức / số dư S16 không bẻ giữa số, menu trượt cao theo chữ, tab chặng xuống dòng, liên hệ xếp dọc khi hẹp) |
| 2026-10-04 | vòng 12: kéo-làm-mới thất bại hiện dải 'Chưa cập nhật được' ở đơn hàng / đặt chỗ / quản lý đặt chỗ / nhóm khách hàng; chọn sân bay ngang + bàn phím gọn lại |
| 2026-10-04 | vòng 12: đóng pha I (gate I 5/5, dogfood meta + picky + mobile + edge, cập nhật ROADMAP / STATE / DECISIONS / sổ QC) |
| 2026-10-04 | vòng 12: bản debug 0.12.0-l12 |
| 2026-10-04 | chốt vòng 12 |
| 2026-10-04 | đóng vòng 12, mở vòng 13 |
| 2026-10-04 | vòng 13: STATE khai pha vòng này V, I, P, R |
| 2026-10-04 | vòng 13: pha V xong, khoá scope (APK ký release, dogfood 4 vai, nợ giao diện; đăng ký dời vòng 14 chờ BE) |
| 2026-10-04 | vòng 13 AC-5: menu ngang ghim tên + Đăng xuất một hàng, đóng bàn phím khi mở menu, xuống dòng thay vì '…' ở màn hẹp, 'Thử lại' lịch bay là nút 48dp, câu rỗng cắt chuỗi gõ dài, ô thống kê cùng cỡ chữ, tấm trượt không chui thanh trạng thái |
| 2026-10-04 | vòng 13 AC-5: ô ngày về trang chủ xuống dòng, tấm trượt có bàn phím cao theo cửa sổ thật (không chui thanh trạng thái) |
| 2026-10-04 | vòng 13: dải 'Chưa cập nhật được' tự tắt khi lần tải kế tiếp thành công (dogfood edge TB-2) |
| 2026-10-04 | vòng 13: menu không kẹt mở khi chạm hai mục liên tiếp (dogfood rushed TB-1) |
| 2026-10-04 | vòng 13: tên thành phố / hãng / tổng tiền không bị cắt ở màn hẹp (chọn điểm 1 cột, thẻ chuyến S16, tổng thanh toán, thẻ hạng vé S12 thu theo màn) |
| 2026-10-04 | vòng 13: đóng pha I (gate I 5/5, dogfood sáu vai, cập nhật ROADMAP / STATE / DECISIONS), chuyển pha P |
| 2026-10-04 | vòng 13: gate P1 xanh (PRODUCTION-READY, BC §3, DEPLOY.md, quyết định pha P) |
| 2026-10-04 | vòng 13: DEPLOY.md sửa lệnh kiểm server giả, STATE pha P2 |
| 2026-10-04 | vòng 13: dogfood lần 2 trên production bằng bản release (chỉ đọc), P2 xong, chuyển pha R |
| 2026-10-04 | chốt vòng 13 |
| 2026-10-04 | đóng vòng 13, mở vòng 14 |
| 2026-10-04 | vòng 14: STATE khai pha vòng này V, I |
| 2026-10-05 | vòng 14: sửa nóng menu kẹt mở khi chạm nhanh hai mục (lưới an toàn tính nhầm cú thả về MỞ là người dùng mở) |
| 2026-10-05 | vòng 14: bản sửa nóng 0.13.1-l13 (menu kẹt mở), rà lại BC §3 và PRODUCTION-READY |
| 2026-10-15 | vòng 14 pha V: Authority đổi hướng — đồng bộ app với web mobile (CAP-UX-07): PRD 7 AC, C38–C45, prototype S3 mới + S71–S74, CAP-AUTH-03 dời vòng 15; scope khoá |
| 2026-10-15 | vòng 14 pha I: trang chủ theo web mobile (slider dịch vụ, phiếu, banner, chuyến bay, điểm đến, hoạt động, vì sao, chân trang), thanh 4 nút dính đáy, S71 Vé máy bay, S73 Đặt chỗ của tôi, S74 Đã lưu, header, mock + test |
| 2026-10-15 | vòng 14 pha I: dogfood picky + edge, sửa nhãn thanh đáy, vùng chạm, lề chân trang, tải lại mục lỗi; gate I 5/5 |
| 2026-10-15 | vòng 14 pha I: dogfood nốt newbie, rushed, breaker, mobile — siết liên kết điểm đến và dataSearch, thanh đáy giới hạn cỡ chữ, hộp ⓘ cuộn, chống chạm dồn nhận phiếu |
| 2026-10-15 | vòng 14 pha P1: soi bug-hunter + reviewer + test-writer, siết ảnh / liên kết / 401 công khai, form giữ qua Tìm lại, 21 test mới, bản 0.14.0-l14 |
| 2026-10-15 | chốt vòng 14: vào pha R, ghi nợ dogfood production |
| 2026-10-15 | đóng vòng 14, mở vòng 15 |
| 2026-10-15 | dogfood production vòng 14: luồng đọc đạt, ghi ba phát hiện |
| 2026-10-15 | bản thử 0.14.1-l14: icon launcher mới (ảnh Authority gửi), BC §3 rà n/a |
| 2026-10-17 | bản vá vòng 15: chọn tiền tệ ở S16 chỉ để xem quy đổi, bỏ apply-price-exchange |
| 2026-10-17 | phát hành 0.14.2-l15: bản vá đổi tiền tệ S16 + icon launcher mới, BC §3 rà lại |
| 2026-10-18 | chuẩn bị Google Play (A1, A2, B4): targetSdk 36, R8 bật, make deploy ra thêm AAB; đề xuất quy ước version (A3) |
| 2026-10-18 | bản bàn giao Google Play 1.0.0 (versionCode 18): chốt quy ước version, cập nhật checklist + DEPLOY |
| 2026-10-18 | STATE: link GitHub release v1.0.0 (bản bàn giao Google Play) |
| 2026-12-02 | 1.1.0: đăng ký đại lý (S77) + sửa giá vé khứ hồi |
| 2026-12-02 | STATE: link GitHub release v1.1.0 |
| 2026-12-03 | 1.1.1: màn đăng ký đại lý theo giao diện web |
| 2026-12-03 | STATE: link GitHub release v1.1.1 |
