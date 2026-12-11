# Android B2B — app bán vé máy bay cho đại lý

App Android native (Kotlin, Jetpack Compose) cho đại lý bán vé: tìm chuyến bay, đặt chỗ, thanh toán, xuất vé, quản lý đơn, khách hàng, quỹ và tài khoản nhân viên theo vai trò. App chạy trên một backend B2B **có sẵn** của khách hàng, nên phần khó là bám đúng hợp đồng API và hành vi của bản web đang chạy.

Làm qua 15 vòng với agent harness của mình (Yêu cầu → Phát triển → Kiểm chứng → Đo → Quyết), 138 quyết định có ghi lý do.

> **Bản công khai đã làm sạch.** Đây là code của một dự án làm cho khách hàng. Tên thương hiệu, domain, email, số điện thoại, địa chỉ, logo và ảnh đã được thay bằng dữ liệu demo (`DemoTravel`, `example.com`, ảnh `DEMO`). Repo không kèm lịch sử commit gốc, tài liệu nghiệp vụ của khách, hay mock server của API; sổ quyết định và nhật ký trong `docs/` là bản trích.

## Quy trình làm việc

Mỗi vòng đi qua các pha sau. Muốn sang pha kế phải qua **gate**: script tự đếm các mục bắt buộc, thiếu mục nào thì chặn.

| Pha | Làm gì |
|---|---|
| V: Yêu cầu | chốt tiêu chí nghiệm thu (`AC-…`), thiết kế, ca biên, rồi khoá phạm vi. Sau đó agent không được hỏi ngược, chỗ mơ hồ thì tự chọn và ghi vào sổ quyết định |
| I: Phát triển | làm, viết test, rồi **dogfood**: agent tự dùng app theo từng vai (`newbie`, `picky`, `edge`, `rushed`, `breaker`, `mobile`) và sửa lỗi tìm được |
| P: Kiểm chứng | soi lỗi, soi code, bổ sung test, rà tương thích ngược, đưa lên production và kiểm lại |
| R: Quyết | đóng sổ, ghi nợ còn lại, chọn việc cho vòng sau |

`Authority` trong tài liệu và comment là người duyệt (mình và phía khách hàng). Agent đề xuất, người chốt.

Xem dấu vết quy trình ở đâu:

- [docs/DECISIONS.md](docs/DECISIONS.md): bản trích sổ quyết định. Mỗi dòng có lý do, giả định đang mang và cách đảo ngược.
- [docs/PHASE-LOG.md](docs/PHASE-LOG.md): nhật ký 15 vòng theo ngày, gồm các đợt dogfood và lần qua gate.
- Comment trong code trỏ về vòng, tiêu chí hoặc quyết định liên quan. Tìm bằng `git grep -nE "dogfood|DECISIONS|AC-[0-9]+"`.

Ví dụ một lỗi đi hết quy trình: vai `rushed` ở vòng 3 chạm dồn nút và tạo ra hai đơn. Nút được giữ khoá tới khi rời màn (`PassengerViewModel.submit`), và `CreateOrderGuardTest` giữ lỗi này không quay lại.

## Cấu trúc

```
app/                 điều hướng, scaffold, màn hình chính
core/model           model + quy tắc kiểm tra dữ liệu dùng chung
core/network         Retrofit/OkHttp, xử lý lỗi, BuildConfig.API_BASE_URL
core/auth            đăng nhập, phiên, phân quyền theo vai trò
core/designsystem    component Compose, màu, chữ, khoảng cách
feature/*            flightsearch, flightinfo, booking, payment, ticket, order,
                     customer, finance, accountadmin, paymentconfig, settings, docs, home
```

Mỗi feature tách `data` (API + DTO), `domain` (quy tắc thuần, có unit test) và `ui` (Compose + ViewModel).

## Chạy

Cần Android SDK và JDK 17+.

```bash
./gradlew testDebugUnitTest   # unit test các quy tắc nghiệp vụ
./gradlew assembleDebug       # build APK debug
```

App cần một backend tương thích để đăng nhập và lấy dữ liệu. Địa chỉ đặt qua Gradle property `apiBaseUrl` (mặc định là host demo, không có server thật phía sau).

## Giấy phép

Code chỉ để tham khảo cho mục đích tuyển dụng; font Inter theo giấy phép SIL OFL (`core/designsystem/INTER-OFL.txt`).
