# Backlog Cải thiện & Tối ưu — `dts-media`

Thư mục này lưu lại các hạng mục bảo mật và kỹ thuật đã được phát hiện nhưng **cố ý tạm hoãn** vì có tác động trực tiếp tới nhiều microservice khác, yêu cầu xoay vòng (rotate) bí mật đồng loạt trên VPS hoặc có nguy cơ phá vỡ contract API hiện hành.

| # | Hạng mục | Mức độ | Lý do tạm hoãn | Chi tiết |
|---|---|---|---|---|
| 01 | Xoay vòng `DB_PASSWORD` (user `postgres` dùng chung) & `JWT_ACCESS_SECRET` toàn cụm | **CRITICAL** | `dts-postgres` (`5434`) đang phục vụ nhiều service (`dts-identity`, `dts-media`, `dts-learning-intelligence`, ...); `JWT_ACCESS_SECRET` dùng chung giữa `dts-identity`, `dts-practice` (ký ticket), `dts-media`, `dts-examination` | [01_shared_secrets_and_postgres_rotation.md](01_shared_secrets_and_postgres_rotation.md) |
| 02 | Xoay vòng credential MinIO (`minioadmin`) trên VPS | **HIGH** | Cần tạo user/credential riêng hoặc đổi đồng bộ `media-minio` & `media-service` và kiểm tra xem có tool/script ngoài dùng thẳng MinIO Console (`9001`) hay không; tuyệt đối không đổi nhầm `MINIO_ENDPOINT` public IP | [02_minio_credentials_rotation.md](02_minio_credentials_rotation.md) |
| 03 | Đánh giá `400` → `404` cho `findActive` & hardening JPA Entity (`@SQLRestriction`, partial unique index) | **MEDIUM** | `MediaServiceTest`, `UploadServiceTest` và `docs/api-blueprint/contract_notes.md` đang khóa hành vi `IllegalArgumentException -> 400` | [03_api_400_to_404_and_entity_hardening.md](03_api_400_to_404_and_entity_hardening.md) |
