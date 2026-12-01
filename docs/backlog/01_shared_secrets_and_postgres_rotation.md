# 01 — Xoay vòng `DB_PASSWORD` (Postgres dùng chung) & `JWT_ACCESS_SECRET` toàn cụm

**Mức độ:** CRITICAL  
**Trạng thái:** Đã tách secret khỏi Git (`application.yml`, `docker-compose.prod.yml`) và nạp qua `/dts/media/.env` với giá trị hiện hành để không gián đoạn hệ thống. Còn lại bước **xoay vòng (rotate)** mật khẩu/secret đồng loạt.

---

## 1. Tại sao chưa đổi ngay trong một service lẻ?

### 1.1. `DB_PASSWORD` (container `dts-postgres` port `5434`)
* Nhiều service backend (`dts-identity-service`, `dts-media`, `dts-learning-intelligence`, ...) đang kết nối vào cùng một PostgreSQL instance với cùng tài khoản `postgres`.
* Nếu đổi password của user `postgres` chỉ để sửa cho `dts-media`, **tất cả các service khác sẽ mất kết nối DB ngay lập tức** (`password authentication failed`).

### 1.2. `JWT_ACCESS_SECRET`
* `dts-identity` ký Access JWT bằng `JWT_ACCESS_SECRET`.
* `dts-practice` dùng **chính secret gốc này** để dẫn xuất các khóa con HMAC-SHA256 ký ticket cho `dts-media` (`simulation-playback`, `simulation-catalog-thumbnail`, `published-question-image`, `simulation-exam/*`).
* Nếu đổi `JWT_ACCESS_SECRET` trên `dts-media` mà không đổi đồng bộ trên `dts-identity` + `dts-practice` + các service verify token khác, toàn bộ API xác thực và phát video/ảnh đề thi sẽ trả `401` / `403`.

---

## 2. Kế hoạch thực hiện khi bảo trì đồng loạt

1. **Tách user DB riêng cho từng service (khuyến nghị mạnh hơn đổi chung `postgres`):**
   ```sql
   CREATE USER dts_media_user WITH PASSWORD '<strong-random-password>';
   GRANT ALL PRIVILEGES ON DATABASE media TO dts_media_user;
   GRANT ALL ON SCHEMA public TO dts_media_user;
   ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO dts_media_user;
   ```
   * Sau đó cập nhật `DB_USERNAME=dts_media_user` và `DB_PASSWORD=<strong-random-password>` trong `/dts/media/.env` mà không đụng bất kỳ service nào khác.
2. **Xoay `JWT_ACCESS_SECRET` toàn cụm:**
   * Sinh secret Base64 ngẫu nhiên mới >= 256-bit (`openssl rand -base64 48`).
   * Cập nhật đồng thời vào GitHub Secrets và `.env` của `dts-identity`, `dts-media`, `dts-practice`, `dts-content-builder`, `dts-examination`, `dts-gateway`, v.v., rồi recreate các container cùng lúc trong khung bảo trì.
