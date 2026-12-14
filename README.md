# Quản lý trung tâm dạy thêm

Ứng dụng Spring Boot 4.0.9 cho nhân sự của trung tâm. Giao diện tiếng Việt dùng Spring MVC, Thymeleaf và Spring Security. Dữ liệu được lưu trong **MySQL 8.4** bằng Spring Data JPA và JDBC. Dữ liệu minh họa là giả lập.

## 1. Chuẩn bị máy

- Cài **JDK 21**, đặt biến `JAVA_HOME` trỏ đến thư mục JDK. Kiểm tra bằng `java -version`.
- Cài và khởi động **MySQL Community Server 8.4** trên máy cá nhân. Cài đặt MySQL Workbench riêng lẻ không thay thế máy chủ MySQL.
- Giải nén mã nguồn. Mở terminal tại thư mục chứa `pom.xml`. Lần đầu Maven Wrapper cần Internet để tải Maven và thư viện. Không cần cài Maven riêng.

## 2. Tạo cơ sở dữ liệu lần đầu

Trong MySQL Workbench hoặc MySQL CLI, đăng nhập bằng tài khoản quản trị **máy cục bộ**. Dùng một cơ sở dữ liệu mới, dành riêng cho đồ án. Chạy từng lệnh dưới đây. Lệnh `CREATE USER` trả về mật khẩu ngẫu nhiên; lưu mật khẩu đó ở chỗ riêng để nhập tại bước 3. Không dùng mật khẩu đăng nhập giao diện web làm mật khẩu MySQL.

```sql
CREATE DATABASE trungtam CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;
CREATE USER 'trungtam'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES
  ON trungtam.* TO 'trungtam'@'127.0.0.1';
```

Nếu đã có tài khoản phù hợp, bỏ qua lệnh tạo người dùng và cấp quyền cho đúng tài khoản. Không xóa cơ sở dữ liệu đang có để chạy lại. Khi mở ứng dụng, Spring khởi tạo các bảng còn thiếu theo thứ tự `schema.sql`, `teaching.sql`, `finance.sql`, `notice.sql` trong `src/main/resources`. Không cần nhập dữ liệu bằng tay.

## 3. Đóng gói và chạy

Kết nối mặc định: `127.0.0.1:3306/trungtam`. Biến `DB_USER` mặc định là `trungtam`, `DB_PORT` mặc định là `3306`. Nếu khác, đặt lại hai biến này trong cùng cửa sổ terminal. Biến `DB_PASSWORD` là bắt buộc.

### Windows PowerShell

```powershell
.\mvnw.cmd -version
.\mvnw.cmd "-DskipTests" package
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu MySQL' -AsSecureString)).Password
java -jar target/trung-tam-1.0.0.jar
```

### Linux/macOS (Bash)

```bash
chmod +x mvnw
./mvnw -version
./mvnw -DskipTests package
read -r -s -p "Mật khẩu MySQL: " DB_PASSWORD; echo
export DB_PASSWORD
java -jar target/trung-tam-1.0.0.jar
```

Mở <http://127.0.0.1:8084/login>. Ứng dụng chỉ lắng nghe trên máy đang chạy. Dùng một trong ba tài khoản mẫu: `demo-admin` (quản trị), `demo-teacher` (giáo viên), `demo-assistant` (trợ giảng). Mật khẩu giao diện web cho cả ba là `Demo-Center-146!`. Không đưa bản dữ liệu mẫu lên Internet.

Để dừng, nhấn Ctrl+C. Chạy lại lệnh `java -jar` trong cùng terminal để mở lại dữ liệu MySQL. Nếu mở terminal khác, nhập lại mật khẩu MySQL. Với cơ sở dữ liệu trống, muốn bỏ dữ liệu mẫu thì đặt `CENTER_SEED=false` và đặt `CENTER_ADMIN_PASSWORD` riêng (10 đến 72 byte) trước lần chạy đầu để tạo tài khoản `admin`. Tắt chế độ mẫu không xóa dữ liệu hoặc tài khoản đã tồn tại. Không đưa tệp mật khẩu, thông tin kết nối riêng hay dữ liệu người thật vào bài nộp.

## 4. Kiểm thử

Các ca kiểm thử tích hợp dùng MySQL 8.4. Dùng tài khoản riêng, chỉ có quyền đối với các cơ sở dữ liệu tạm có tiền tố `j2eetest`. Không cấp quyền vào dữ liệu ứng dụng và không dùng tài khoản quản trị để chạy kiểm thử. Tạo tài khoản một lần trên **máy cục bộ**:

```sql
CREATE USER 'trungtam_test'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, DROP, REFERENCES
  ON `j2eetest%`.* TO 'trungtam_test'@'127.0.0.1';
```

Hãy đặt mật khẩu được MySQL trả về vào `TEST_DB_PASSWORD`, không lưu vào mã nguồn. Nếu chạy máy chủ ở cổng khác, đặt `TEST_DB_PORT` (mặc định 3306). Tên tài khoản có thể đổi qua `TEST_DB_USER` (mặc định `trungtam_test`).

Trên Windows PowerShell:

```powershell
$env:TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu MySQL kiểm thử' -AsSecureString)).Password
.\mvnw.cmd test
```

Trên Linux/macOS (Bash):

```bash
read -r -s -p "Mật khẩu MySQL kiểm thử: " TEST_DB_PASSWORD; echo
export TEST_DB_PASSWORD
./mvnw test
```

Mỗi ngữ cảnh ứng dụng kiểm thử tạo một cơ sở dữ liệu tạm mang tên riêng rồi xóa khi đóng. Có thể chạy riêng nhóm đối chiếu MySQL bằng `.\mvnw.cmd "-Dtest=MySqlIT" test` hoặc `./mvnw -Dtest=MySqlIT test`.

Khi trình diễn, có thể xem `SELECT VERSION();` và `SHOW TABLES FROM trungtam;` trong MySQL. Bảng `google_staff_access` lưu các yêu cầu và tài khoản đã liên kết. Nếu gặp `Access denied`, kiểm tra mật khẩu, tên tài khoản và quyền của tài khoản trên đúng nhóm cơ sở dữ liệu. Nếu gặp `Communications link failure`, kiểm tra dịch vụ MySQL và cổng.

## 5. Đường đi khi trình diễn


1. Quản trị viên mở Học viên, Phụ huynh, Lớp học và Ghi danh. Một phụ huynh có thể liên kết với nhiều học viên. Mỗi lượt ghi danh có ngày bắt đầu học riêng.
2. Phân công giáo viên ở Nhân sự, tạo hai buổi tại Lịch học. Khi gia đình gọi, quản trị hoặc giáo viên phụ trách ghi nhận đúng người gọi; giáo viên của lớp duyệt.
3. Quản trị đặt học phí và lập khoản thu, ví dụ 800.000 ₫ trọn khóa, ghi nhận đã thu 300.000 ₫ và xem còn phải thu 500.000 ₫.
4. Giáo viên phụ trách xin dạy thay; quản trị chọn một tài khoản giáo viên khác và đặt đơn giá cho người dạy thực tế. Người thay hoàn thành buổi đó. Buổi kế tiếp vẫn giữ giáo viên đã phân công; bảng công chỉ ghi khoản của người dạy thay cho buổi này. Trợ giảng hỗ trợ điểm danh, không thay giáo viên hoàn thành buổi.
5. Bảng tài chính phân biệt khoản đã lập, thực thu, còn phải thu, công phát sinh, thực chi và dòng tiền. Dòng tiền không phải lợi nhuận. Không thanh toán thật, không có tài khoản cho gia đình, và không tích hợp Zalo.

Học phí tính theo buổi chỉ dành cho lớp 1:1. Khi hoàn thành, cần đúng một học viên đang ghi danh, có phương án học phí, và giáo viên thực dạy đã được đặt đơn giá. Hủy buổi không tính học phí theo buổi hoặc công dạy.


## Đăng nhập bằng Google (tùy chọn)

Khi chạy trên máy cá nhân, chỉ cần tên đăng nhập và mật khẩu. Để bật Google cho bản trực tuyến:

1. Dùng cơ sở dữ liệu riêng, tắt dữ liệu mẫu (`CENTER_SEED=false`), đặt `CENTER_ADMIN_PASSWORD` và đăng nhập thử bằng tài khoản `admin`. Các tài khoản có tên bắt đầu bằng `demo-` không được duyệt yêu cầu hay liên kết Google.
2. Trong Google Auth Platform, tạo ứng dụng khách loại **Web application** dành cho trung tâm. Thêm chính xác địa chỉ sau vào **Authorized redirect URIs**:
   `https://j2ee-production-976c945b.up.railway.app/login/oauth2/code/google`
   Nếu đổi tên miền, cập nhật đồng thời địa chỉ trong `GoogleLogin.java`, cấu hình của Google và bài kiểm thử chuyển hướng.
3. Đặt `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET` trong phần biến môi trường riêng của dịch vụ Spring Boot rồi khởi động lại. Thiếu một trong hai biến thì nút đăng nhập bằng Google sẽ ẩn. Chỉ yêu cầu `openid`, `email` và `profile`.
4. Nhân viên chọn **Đăng nhập bằng Google**, dùng Gmail hoặc tài khoản Google Workspace có địa chỉ đã xác minh thuộc tên miền của tổ chức. Lần đầu, hệ thống lưu yêu cầu nhưng chưa cho truy cập.
5. Quản trị viên mở **Nhân sự → Duyệt đăng nhập bằng Google**, kiểm tra địa chỉ email rồi chọn đúng tài khoản nhân viên. Nếu chưa có, tạo tài khoản và chọn vai trò ở trang Nhân sự. Sau khi được duyệt, nhân viên đăng nhập lại. Mỗi tài khoản chỉ liên kết với một tài khoản Google.
6. Chọn **Từ chối yêu cầu** hoặc **Thu hồi quyền đăng nhập bằng Google** khi cần. Phiên Google đã bị thu hồi sẽ kết thúc ở yêu cầu tiếp theo. Mật khẩu nội bộ không bị thay đổi.

Có thể kiểm tra riêng giao diện và phân quyền mà không cần tài khoản Google hoặc MySQL:
`./mvnw -Dtest=GoogleLoginTest,GoogleApprovalTest,GoogleDisabledTest test`.
Kiểm tra liên kết tài khoản trên MySQL với `./mvnw -Dtest=GoogleAccessIT test` sau khi cấu hình cơ sở dữ liệu kiểm thử.
