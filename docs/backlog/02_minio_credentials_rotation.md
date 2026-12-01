# 02 — Xoay vòng Credential MinIO (`minioadmin`) trên VPS

**Mức độ:** HIGH  
**Trạng thái:** Tạm hoãn để rà soát xem có script/client ngoài hoặc công cụ backup nào đang đăng nhập MinIO Console (`9001`) bằng `minioadmin` hay không.

---

## 1. Phạm vi ảnh hưởng & Lưu ý sống còn

* **Các service khác (`dts-practice`, `dts-content-builder`, `dts-app`, `dts-system-fontend`)** không cấu hình credential MinIO trực tiếp — chúng nhận **Presigned URL** do `dts-media` ký hoặc đọc ảnh public từ bucket `media`.
* **Tuyệt đối giữ nguyên `MINIO_ENDPOINT=http://103.20.96.85:9000` (hoặc HTTPS domain tương đương sau này):**
  * `dts-app` (`question-image-service.ts`) chặn cứng URL trả về nếu host là `localhost`, `127.0.0.1`, `minio`, hoặc `dts-media`.
  * `dts-content-builder` (`SimulationMediaClient.java`) đối chiếu chặt scheme/host/port của Presigned URL.

---

## 2. Quy trình thay thế `minioadmin` an toàn

1. Kiểm tra trên VPS xem có cronjob/script backup nào dùng `mc alias` với `minioadmin` không.
2. Trong lúc bảo trì ngắn:
   * Tạo service account / access key riêng trên MinIO Console (chỉ cấp quyền trên 2 bucket `media` và `media-private`), hoặc đổi `MINIO_ROOT_USER` & `MINIO_ROOT_PASSWORD` sang giá trị ngẫu nhiên mạnh trong `/dts/media/.env`.
   * Cập nhật `MINIO_ACCESS_KEY` & `MINIO_SECRET_KEY` khớp nhau trong `/dts/media/.env`.
   * Chạy `docker compose up -d --force-recreate minio media-service` tại `/dts/media`.
3. Kiểm chứng:
   * `GET /api/v1/media/{publicId}` trả Presigned URL tải được.
   * `POST /api/v1/media/admin/{mediaId}/storage-proof` (hoặc `readiness-check`) thông qua `MediaStorageGuard` hoạt động bình thường.
4. *(Tùy chọn)* Giới hạn port MinIO Console (`9001`) chỉ bind `127.0.0.1:9001:9001` và truy cập qua SSH tunnel thay vì mở public ra Internet.
