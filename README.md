# Mầm: Ứng dụng quản lý trung tâm dạy thêm

Mầm giúp trung tâm quản lý hồ sơ học viên và phụ huynh, ghi danh, xếp lịch học, phân công giáo viên và theo dõi học phí, thù lao. Giáo viên có thể điểm danh, duyệt yêu cầu xin nghỉ, giao bài tập và đăng thông báo cho lớp.

Ứng dụng sử dụng Java 21 và Spring Boot 4.0.9. Giao diện tiếng Việt được xây dựng bằng Spring MVC và Thymeleaf. Spring Security xử lý đăng nhập và phân quyền. Dữ liệu được lưu trong **MySQL 8.4**, truy cập qua Spring Data JPA và JDBC. Toàn bộ dữ liệu mẫu là hư cấu.

## 1. Chuẩn bị

- Cài **JDK 21**, đặt `JAVA_HOME` trỏ đến thư mục JDK rồi chạy `java -version` để kiểm tra.
- Cài và khởi động **MySQL Community Server 8.4** trên máy cá nhân. Nếu chỉ cài MySQL Workbench, bạn vẫn cần cài MySQL Server.
- Giải nén mã nguồn và mở cửa sổ dòng lệnh tại thư mục chứa `pom.xml`. Lần chạy đầu tiên, Maven Wrapper cần kết nối Internet để tải Maven và các thư viện. Không cần cài Maven riêng.

## 2. Tạo cơ sở dữ liệu

Mở MySQL Workbench hoặc MySQL CLI và đăng nhập bằng tài khoản quản trị MySQL trên máy cá nhân. Chạy lần lượt các lệnh sau để tạo cơ sở dữ liệu và tài khoản riêng cho ứng dụng. Lưu mật khẩu ngẫu nhiên do `CREATE USER` trả về để dùng ở bước 3.

```sql
CREATE DATABASE trungtam CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;
CREATE USER 'trungtam'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES
  ON trungtam.* TO 'trungtam'@'127.0.0.1';
```

Nếu đã có tài khoản MySQL phù hợp, bỏ qua `CREATE USER` và sửa tên tài khoản trong lệnh `GRANT`. Không cần xóa cơ sở dữ liệu khi chạy lại ứng dụng.

Khi khởi động, ứng dụng tự tạo các bảng còn thiếu bằng cách chạy `schema.sql`, `teaching.sql`, `finance.sql` và `notice.sql` trong `src/main/resources`.

## 3. Đóng gói và chạy ứng dụng

Mặc định, ứng dụng kết nối đến `127.0.0.1:3306/trungtam` bằng tài khoản `trungtam`. Nếu dùng tài khoản hoặc cổng khác, đặt `DB_USER` hoặc `DB_PORT` trong cửa sổ dòng lệnh đang dùng. Khi được hỏi, nhập mật khẩu MySQL ở bước 2 để đặt `DB_PASSWORD`.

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

### Đăng nhập

Mở <http://127.0.0.1:8084/login> trên máy đang chạy ứng dụng. Theo mặc định, chỉ máy này truy cập được.

| Vai trò | Tên đăng nhập |
| --- | --- |
| Quản trị viên | `demo-admin` |
| Giáo viên | `demo-teacher` |
| Trợ giảng | `demo-assistant` |

Cả ba tài khoản mẫu dùng mật khẩu `Demo-Center-146!`. Chỉ dùng các tài khoản này trên máy cá nhân.

Nhấn `Ctrl+C` để dừng. Muốn mở lại, chạy `java -jar target/trung-tam-1.0.0.jar` trong cùng cửa sổ. Dữ liệu vẫn được lưu trong MySQL. Nếu mở cửa sổ mới, đặt lại các biến môi trường đã dùng.

**Nếu không dùng dữ liệu mẫu:** Trước lần chạy đầu tiên với cơ sở dữ liệu trống, đặt `CENTER_SEED=false` và `CENTER_ADMIN_PASSWORD` để tạo tài khoản `admin`. Mật khẩu phải có ít nhất 10 ký tự và không quá 72 byte khi mã hóa UTF-8. Tắt chế độ dữ liệu mẫu không xóa các tài khoản hay dữ liệu đã có. Không đưa mật khẩu riêng, thông tin kết nối hoặc dữ liệu cá nhân thật vào bài nộp.

## 4. Kiểm thử

Các bài kiểm thử tích hợp sử dụng MySQL 8.4. Dùng tài khoản quản trị MySQL trên máy cá nhân để chạy các lệnh sau một lần. Tài khoản `trungtam_test` chỉ có quyền trên các cơ sở dữ liệu tạm có tên bắt đầu bằng `j2eetest`. Không cấp quyền trên cơ sở dữ liệu của ứng dụng và không dùng tài khoản quản trị để chạy kiểm thử.

```sql
CREATE USER 'trungtam_test'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, DROP, REFERENCES
  ON `j2eetest%`.* TO 'trungtam_test'@'127.0.0.1';
```

Khi được hỏi, nhập mật khẩu do `CREATE USER` trả về để đặt `TEST_DB_PASSWORD`. Không lưu mật khẩu trong mã nguồn. Nếu dùng cổng hoặc tài khoản khác, đặt `TEST_DB_PORT` (mặc định `3306`) hoặc `TEST_DB_USER` (mặc định `trungtam_test`).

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

Mỗi lần Spring khởi tạo môi trường kiểm thử, ứng dụng tạo một cơ sở dữ liệu tạm có tên riêng và xóa nó khi kết thúc. Để chỉ chạy nhóm kiểm thử `MySqlIT`, dùng `.\mvnw.cmd "-Dtest=MySqlIT" test` trên PowerShell hoặc `./mvnw -Dtest=MySqlIT test` trên Bash.

### Kiểm tra kết nối MySQL

- Chạy `SELECT VERSION();` để xem phiên bản MySQL và `SHOW TABLES FROM trungtam;` để xem các bảng của ứng dụng.
- `Access denied`: kiểm tra tên tài khoản, mật khẩu và quyền trên cơ sở dữ liệu đang dùng.
- `Communications link failure`: kiểm tra MySQL Server đã khởi động chưa và ứng dụng có kết nối đúng cổng không.

## 5. Hướng dẫn chạy thử

Ví dụ sau dùng lớp **Tiếng Anh 7** trong dữ liệu mẫu. Để đổi vai trò, hãy đăng xuất rồi đăng nhập bằng tài khoản tương ứng.

1. **Xem hồ sơ và ghi danh.** Đăng nhập bằng `demo-admin`. Mở **Ghi danh** để xem ngày bắt đầu học của Nguyễn Minh An. Vào **Phụ huynh**, tạo hồ sơ và liên kết với An. Một phụ huynh có thể liên kết với nhiều học viên.
2. **Phân công giáo viên và xếp lịch.** Trong **Nhân sự**, phân công `demo-teacher` phụ trách lớp Tiếng Anh 7 và tạo thêm một tài khoản giáo viên để dạy thay. Trong **Lịch học**, chọn ngày bắt đầu là hôm nay, nhập giờ học và đặt **Số tuần** là 2.
3. **Thu học phí.** Trong **Tài chính**, đặt mức học phí trọn khóa của An là 800.000 ₫ rồi lập khoản thu. Lập phiếu thu 300.000 ₫ và kiểm tra số tiền còn phải thu là 500.000 ₫.
4. **Duyệt yêu cầu xin nghỉ.** Mở buổi học hôm nay, chọn phụ huynh đã gọi xin nghỉ cho An và nhập lý do. Đăng nhập bằng `demo-teacher` để duyệt yêu cầu.
5. **Phân công dạy thay.** Giáo viên phụ trách gửi yêu cầu tìm người dạy thay cho buổi học hôm nay. Quản trị viên mở **Lịch học → Việc cần xử lý** để phân công giáo viên khác. Trong **Tài chính**, đặt mức thù lao cho giáo viên dạy thay là 150.000 ₫ mỗi buổi.
6. **Hoàn thành buổi học.** Đăng nhập bằng tài khoản của giáo viên dạy thay, điểm danh học viên còn lại, giao bài tập và xác nhận hoàn thành. Kiểm tra buổi học tuần sau vẫn do giáo viên được phân công ban đầu phụ trách.
7. **Đối chiếu thu chi.** Kiểm tra phiếu thu 300.000 ₫ và khoản thù lao 150.000 ₫ của giáo viên dạy thay. Khoản thù lao chưa thanh toán chưa tính vào thực chi. Dòng tiền thuần bằng thực thu trừ thực chi, không phải lợi nhuận.

**Học phí theo buổi** chỉ áp dụng cho lớp một kèm một (1:1). Khi xác nhận hoàn thành, lớp phải có đúng một học viên đang theo học, học viên đã được đặt mức học phí và giáo viên trực tiếp giảng dạy đã được đặt mức thù lao. Buổi học bị hủy không phát sinh học phí theo buổi hay thù lao.

Trợ giảng được phân công có thể hỗ trợ điểm danh nhưng không thể xác nhận hoàn thành buổi học. Ứng dụng chỉ ghi nhận thu chi, không xử lý thanh toán trực tuyến. Học viên và phụ huynh chưa có tài khoản đăng nhập. Ứng dụng không tích hợp Zalo.

## 6. Đăng nhập bằng Google (tùy chọn)

Khi chạy trên máy cá nhân, chỉ cần dùng tên đăng nhập và mật khẩu ở mục 3. Các bước sau dành cho bản trực tuyến.

### Cấu hình

1. Dùng cơ sở dữ liệu riêng, đặt `CENTER_SEED=false` và `CENTER_ADMIN_PASSWORD` trước lần chạy đầu tiên. Đăng nhập thử bằng tài khoản `admin`. Tài khoản bắt đầu bằng `demo-` không thể duyệt yêu cầu hay liên kết với Google.
2. Trong Google Auth Platform, tạo ứng dụng khách loại **Web application**. Thêm địa chỉ sau vào **Authorized redirect URIs**:

   `https://j2ee-production-976c945b.up.railway.app/login/oauth2/code/google`
   Nếu đổi tên miền, cập nhật đồng thời địa chỉ trong `GoogleLogin.java`, cấu hình của Google và bài kiểm thử chuyển hướng.
3. Đặt `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET` trong phần biến môi trường riêng của dịch vụ Spring Boot rồi khởi động lại. Nếu thiếu một trong hai biến, ứng dụng sẽ ẩn nút đăng nhập bằng Google. Phạm vi truy cập gồm `openid`, `email` và `profile`.
### Duyệt quyền đăng nhập

1. Nhân viên chọn **Đăng nhập bằng Google** và dùng địa chỉ Gmail đã xác minh hoặc tài khoản Google Workspace có địa chỉ đã xác minh thuộc tên miền của tổ chức. Lần đầu đăng nhập, nhân viên phải chờ quản trị viên duyệt.
2. Quản trị viên mở **Nhân sự → Duyệt đăng nhập bằng Google**, đối chiếu địa chỉ email và chọn tài khoản nhân viên tương ứng. Nếu chưa có tài khoản, tạo tài khoản và chọn vai trò tại trang **Nhân sự**.
3. Sau khi được duyệt, nhân viên đăng nhập lại bằng Google. Mỗi tài khoản nhân viên chỉ liên kết với một tài khoản Google. Bảng `google_staff_access` lưu yêu cầu và thông tin liên kết.
Quản trị viên có thể chọn **Từ chối yêu cầu** hoặc **Thu hồi quyền đăng nhập bằng Google**. Khi quyền bị thu hồi, ứng dụng sẽ yêu cầu đăng nhập lại ở lần truy cập tiếp theo. Mật khẩu nội bộ không thay đổi.

### Kiểm thử

Để kiểm tra giao diện và phân quyền, không cần tài khoản Google hay MySQL:
`./mvnw -Dtest=GoogleLoginTest,GoogleApprovalTest,GoogleDisabledTest test`.
Kiểm tra liên kết tài khoản trên MySQL với `./mvnw -Dtest=GoogleAccessIT test` sau khi cấu hình cơ sở dữ liệu kiểm thử.
