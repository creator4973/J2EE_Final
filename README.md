# Mầm: Ứng dụng quản lý trung tâm dạy thêm

Mầm giúp trung tâm quản lý hồ sơ học viên và phụ huynh, ghi danh học viên vào lớp, xếp lịch học, phân công giáo viên và theo dõi học phí, thù lao giảng dạy. Giáo viên có thể điểm danh, duyệt yêu cầu xin nghỉ học, giao bài tập và đăng thông báo cho lớp.

Ứng dụng sử dụng Java 21 và Spring Boot 4.0.9. Giao diện tiếng Việt được xây dựng bằng Spring MVC và Thymeleaf. Spring Security xử lý đăng nhập và phân quyền. Dữ liệu được lưu trong **MySQL 8.4**, truy cập qua Spring Data JPA và JDBC. Toàn bộ dữ liệu mẫu là hư cấu.

## 1. Chuẩn bị

- Cài **JDK 21** và đặt biến môi trường `JAVA_HOME` trỏ đến thư mục cài JDK. Mở cửa sổ dòng lệnh mới, chạy `java -version` và kiểm tra xem phiên bản Java có phải là 21 không.
- Cài và khởi động **MySQL Community Server 8.4** trên máy cá nhân. Nếu chỉ cài MySQL Workbench, bạn vẫn cần cài MySQL Server.
- Nếu tải mã nguồn dưới dạng ZIP, hãy giải nén trước. Mở PowerShell (Windows) hoặc Bash (Linux/macOS) tại thư mục chứa `pom.xml`. Lần đầu chạy `mvnw`, máy cần kết nối Internet để tải Maven và các thư viện. Không cần cài Maven riêng.

## 2. Tạo cơ sở dữ liệu

Trong MySQL Workbench, kết nối đến MySQL trên máy bằng tài khoản quản trị rồi mở một thẻ SQL. Bạn cũng có thể dùng chương trình dòng lệnh `mysql`. Chạy lần lượt các lệnh dưới đây. Sau lệnh `CREATE USER`, sao chép mật khẩu trong bảng kết quả để dùng ở bước 3. Đây là mật khẩu của tài khoản MySQL `trungtam`, không phải mật khẩu quản trị MySQL hay mật khẩu đăng nhập Mầm.

```sql
CREATE DATABASE trungtam CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;
CREATE USER 'trungtam'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES
  ON trungtam.* TO 'trungtam'@'127.0.0.1';
```

Nếu đã có tài khoản MySQL riêng cho ứng dụng, bỏ qua `CREATE USER` và thay `'trungtam'@'127.0.0.1'` trong lệnh `GRANT` bằng tài khoản đó. Những lần chạy sau, dùng lại cơ sở dữ liệu và tài khoản đã tạo.

Khi khởi động, ứng dụng tự tạo các bảng còn thiếu bằng cách chạy `schema.sql`, `teaching.sql`, `finance.sql` và `notice.sql` trong `src/main/resources`.

## 3. Đóng gói và chạy ứng dụng

Quay lại PowerShell hoặc Bash ở bước 1. Ứng dụng mặc định dùng tài khoản `trungtam` để kết nối đến `127.0.0.1:3306/trungtam`. Nếu dùng tài khoản hoặc cổng khác, đặt biến môi trường `DB_USER` hoặc `DB_PORT` trong cửa sổ này.

**Chạy với dữ liệu mẫu:** Không cần thiết lập thêm.

**Không dùng dữ liệu mẫu:** Với cơ sở dữ liệu mới, trước khi khởi động lần đầu, đặt `CENTER_SEED=false` và dùng `CENTER_ADMIN_PASSWORD` để đặt mật khẩu cho tài khoản `admin`. Mật khẩu cần ít nhất 10 ký tự và không quá 72 byte khi mã hóa UTF-8. `CENTER_SEED=false` không xóa các tài khoản hoặc dữ liệu đã có.

Chạy từng lệnh theo thứ tự trong phần dành cho hệ điều hành của bạn. Khi thấy dòng `Mật khẩu MySQL`, nhập mật khẩu của tài khoản MySQL ở bước 2 rồi nhấn Enter. Lệnh này sẽ đặt `DB_PASSWORD`.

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

Khi ứng dụng khởi động xong, giữ cửa sổ dòng lệnh mở. Dùng trình duyệt trên cùng máy để mở <http://127.0.0.1:8084/login>. Mặc định, máy khác không truy cập được. Nếu dùng dữ liệu mẫu, đăng nhập bằng một trong ba tài khoản sau:

| Vai trò | Tên đăng nhập |
| --- | --- |
| Quản trị viên | `demo-admin` |
| Giáo viên | `demo-teacher` |
| Trợ giảng | `demo-assistant` |

Cả ba tài khoản mẫu dùng mật khẩu `Demo-Center-146!`. Chỉ dùng các tài khoản này trên máy cá nhân.

Để dừng ứng dụng, quay lại cửa sổ dòng lệnh và nhấn `Ctrl+C`. Để chạy lại, dùng lệnh `java -jar target/trung-tam-1.0.0.jar` trong cùng cửa sổ. Nếu mở cửa sổ mới, vào thư mục chứa `pom.xml` và đặt lại các biến môi trường đã dùng, kể cả `DB_PASSWORD`. Dữ liệu vẫn được lưu trong MySQL.

Không đưa mật khẩu riêng, thông tin kết nối hoặc dữ liệu cá nhân thật vào bài nộp.

## 4. Kiểm thử

Nếu chỉ muốn chạy thử ứng dụng, có thể bỏ qua phần này và xem mục 5.

Các bài kiểm thử tích hợp dùng MySQL 8.4. Dùng tài khoản quản trị MySQL để chạy các lệnh sau trong Workbench hoặc chương trình `mysql`. Lưu mật khẩu mà `CREATE USER` tạo cho `trungtam_test`. Tài khoản này chỉ có quyền trên các cơ sở dữ liệu tạm có tên bắt đầu bằng `j2eetest`. Không cấp quyền cho tài khoản này trên `trungtam` và không dùng tài khoản quản trị để chạy kiểm thử.

```sql
CREATE USER 'trungtam_test'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, DROP, REFERENCES
  ON `j2eetest%`.* TO 'trungtam_test'@'127.0.0.1';
```

Mở PowerShell hoặc Bash tại thư mục chứa `pom.xml`. Nếu dùng cổng hoặc tài khoản khác, đặt `TEST_DB_PORT` (mặc định `3306`) hoặc `TEST_DB_USER` (mặc định `trungtam_test`) trước khi chạy các lệnh dưới đây. Khi thấy dòng `Mật khẩu MySQL kiểm thử`, nhập mật khẩu của tài khoản kiểm thử để đặt `TEST_DB_PASSWORD`.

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

Các bài kiểm thử dùng cơ sở dữ liệu tạm riêng và xóa chúng khi kết thúc. Nếu chỉ muốn chạy `MySqlIT`, thay lệnh cuối bằng `.\mvnw.cmd "-Dtest=MySqlIT" test` trên PowerShell hoặc `./mvnw -Dtest=MySqlIT test` trên Bash.

### Kiểm tra kết nối MySQL

- Trong MySQL Workbench hoặc chương trình `mysql`, chạy `SELECT VERSION();` để xem phiên bản MySQL. Sau khi khởi động ứng dụng lần đầu, chạy `SHOW TABLES FROM trungtam;` để xem các bảng đã tạo.
- `Access denied`: kiểm tra tên tài khoản, mật khẩu và quyền trên cơ sở dữ liệu đang dùng.
- `Communications link failure`: kiểm tra MySQL Server đã khởi động chưa và ứng dụng có kết nối đúng cổng không.

## 5. Hướng dẫn chạy thử

Lớp **Tiếng Anh 7** trong dữ liệu mẫu có hai học viên: Nguyễn Minh An và Lê Ngọc Hà. Bắt đầu với tài khoản `demo-admin` ở mục 3. Khi cần đổi tài khoản, hãy đăng xuất rồi đăng nhập lại.

1. **Thêm phụ huynh cho An.** Mở **Ghi danh** để xem ngày An bắt đầu học. Vào **Phụ huynh**, nhập họ tên và số điện thoại giả định rồi chọn **Lưu hồ sơ**. Trong **Liên kết với học viên**, chọn hồ sơ vừa tạo và Nguyễn Minh An, nhập quan hệ với An (ví dụ: mẹ) rồi chọn **Lưu liên kết**.
2. **Phân công giáo viên.** Vào **Nhân sự → Phân công theo lớp**, chọn lớp Tiếng Anh 7, tài khoản `demo-teacher` và nhiệm vụ **Giáo viên phụ trách**, rồi chọn **Lưu phân công**. Tạo thêm một tài khoản có vai trò **Giáo viên** để dùng ở bước 7 và 8.
3. **Xếp lịch cho hai tuần.** Vào **Lịch học → Tạo lịch học hằng tuần**, chọn lớp Tiếng Anh 7 và giáo viên phụ trách. Chọn hôm nay làm **Ngày học đầu tiên**, nhập giờ học, đặt **Số tuần** là 2 rồi chọn **Tạo lịch**.
4. **Thu một phần học phí.** Vào **Tài chính → Mức học phí**. Ở dòng của An, chọn **Trọn khóa**, nhập `800000`, chọn **Lưu mức thu** rồi chọn **Lập học phí**. Trong **Học phí từng học viên**, chọn **Lập phiếu thu** cho An, nhập `300000` và chọn **Lưu phiếu thu**. Cột **Còn phải thu** sẽ hiển thị **500.000 ₫**.
5. **Ghi nhận cuộc gọi xin nghỉ.** Vào **Lịch học** và mở buổi Tiếng Anh 7 hôm nay. Ở dòng của An, chọn phụ huynh vừa liên kết, nhập lý do và chọn **Ghi nhận yêu cầu xin nghỉ**.
6. **Duyệt đơn nghỉ và yêu cầu dạy thay.** Đăng nhập bằng `demo-teacher` rồi mở lại buổi học hôm nay. Chọn **Duyệt yêu cầu** cho An. Trong **Quản lý buổi học**, nhập lý do cần người dạy thay rồi chọn **Yêu cầu dạy thay hoặc trợ giảng**.
7. **Chọn giáo viên dạy thay.** Đăng nhập lại bằng `demo-admin`. Vào **Lịch học → Việc cần xử lý → Phân công**, chọn giáo viên đã tạo ở bước 2 rồi chọn **Xác nhận dạy thay**. Vào **Tài chính → Thù lao giáo viên**, đặt thù lao cho giáo viên này là `150000` đồng mỗi buổi.
8. **Điểm danh và giao bài tập.** Đăng nhập bằng tài khoản giáo viên dạy thay rồi mở buổi học hôm nay. Kiểm tra An được ghi **Nghỉ có phép** và chọn **Có mặt** cho Hà. Nhập nội dung và hạn nộp rồi chọn **Giao bài tập**. Kiểm tra lại điểm danh trước khi chọn **Hoàn thành buổi học**.
9. **Kiểm tra kết quả.** Đăng nhập lại bằng `demo-admin`. Trong **Lịch học**, kiểm tra buổi tuần sau vẫn do giáo viên ban đầu phụ trách. Trong **Tài chính**, kiểm tra phiếu thu **300.000 ₫** của An và khoản thù lao **150.000 ₫** của giáo viên dạy thay. Khoản thù lao này chưa tính vào thực chi vì trung tâm chưa trả tiền.

**Học phí theo buổi** chỉ áp dụng cho lớp một kèm một (1:1). Khi hoàn thành buổi học, lớp phải có đúng một học viên đang theo học. Quản trị viên cần đặt trước mức học phí cho học viên và mức thù lao cho giáo viên trực tiếp dạy. Buổi học bị hủy không phát sinh học phí theo buổi hay thù lao.

Trợ giảng được phân công có thể hỗ trợ điểm danh nhưng không thể xác nhận hoàn thành buổi học. Học viên và phụ huynh chưa có tài khoản đăng nhập. Ứng dụng ghi nhận thu chi nhưng không xử lý thanh toán trực tuyến hay gửi tin qua Zalo.

## 6. Đăng nhập bằng Google (tùy chọn)

Có thể bỏ qua mục này khi chạy thử trên máy cá nhân. Các bước dưới đây dành cho người triển khai ứng dụng trực tuyến.

### Cấu hình

1. Dùng cơ sở dữ liệu riêng. Trước lần chạy đầu tiên, đặt `CENTER_SEED=false` và `CENTER_ADMIN_PASSWORD`. Khởi động ứng dụng rồi đăng nhập bằng tài khoản `admin` và mật khẩu vừa đặt. Tài khoản có tên bắt đầu bằng `demo-` không thể liên kết với Google hoặc duyệt yêu cầu đăng nhập bằng Google.
2. Trong Google Auth Platform, tạo **OAuth client** loại **Web application**. Thêm địa chỉ sau vào mục **Authorized redirect URIs**:

   `https://j2ee-production-976c945b.up.railway.app/login/oauth2/code/google`

   Nếu dùng tên miền khác, hãy sửa địa chỉ này trong `GoogleLogin.java`, trong Google Auth Platform và trong bài kiểm thử chuyển hướng.
3. Đặt hai biến môi trường `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET` trên dịch vụ chạy Spring Boot rồi khởi động lại. Nếu thiếu một trong hai biến, trang đăng nhập sẽ không hiện nút **Đăng nhập bằng Google**. Ứng dụng yêu cầu ba phạm vi truy cập: `openid`, `email` và `profile`.

### Duyệt yêu cầu đăng nhập lần đầu

1. **Nhân viên** chọn **Đăng nhập bằng Google** và dùng tài khoản Gmail hoặc Google Workspace có địa chỉ email đã xác minh. Với Google Workspace, email phải thuộc tên miền của tổ chức. Trang **Đang chờ duyệt** cho biết quản trị viên chưa cấp quyền truy cập.
2. **Quản trị viên** mở **Nhân sự → Duyệt đăng nhập bằng Google** và đối chiếu địa chỉ email với nhân viên. Nếu nhân viên chưa có tài khoản trong Mầm, tạo tài khoản và chọn vai trò tại **Nhân sự**. Sau đó quay lại yêu cầu, chọn đúng tài khoản nhân viên rồi nhấn **Duyệt đăng nhập**.
3. **Nhân viên** đăng nhập lại bằng chính tài khoản Google vừa được duyệt. Mỗi tài khoản nhân viên chỉ liên kết với một tài khoản Google. Ứng dụng lưu yêu cầu và thông tin liên kết trong bảng `google_staff_access`.

Quản trị viên có thể chọn **Từ chối yêu cầu** khi yêu cầu còn chờ duyệt hoặc **Thu hồi quyền đăng nhập bằng Google** khi tài khoản đã liên kết. Phiên đăng nhập bằng Google kết thúc ở lần truy cập tiếp theo sau khi bị thu hồi quyền. Mật khẩu đăng nhập vào Mầm không thay đổi.

### Kiểm thử

Để kiểm tra giao diện và phân quyền mà không cần tài khoản Google hay MySQL, chạy `./mvnw -Dtest=GoogleLoginTest,GoogleApprovalTest,GoogleDisabledTest test`.

Sau khi cấu hình MySQL theo mục 4, chạy `./mvnw -Dtest=GoogleAccessIT test` để kiểm tra việc liên kết tài khoản.
