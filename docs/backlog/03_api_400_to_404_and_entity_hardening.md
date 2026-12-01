# 03 — Chuẩn hóa `400` → `404` & Hardening Tầng Entity/Index

**Mức độ:** MEDIUM  
**Trạng thái:** Tạm hoãn để không phá vỡ test hiện hành (`MediaServiceTest`, `UploadServiceTest`) và contract đã ghi nhận trong [contract_notes.md](../api-blueprint/contract_notes.md).

---

## 1. Chuyển `400 Bad Request` → `404 Not Found` cho resource không tồn tại / đã xóa mềm

* Hiện tại `MediaService.findActive(UUID)` và `UploadService.confirmUpload(...)` ném `IllegalArgumentException`, dẫn tới HTTP `400 Bad Request` thay vì `404 Not Found`.
* Trước khi đổi sang `404` (`ResourceNotFoundException` hoặc `ResponseStatusException(HttpStatus.NOT_FOUND, ...)`):
  1. Kiểm tra tất cả caller ở `dts-system-fontend`, `dts-app`, `dts-content-builder`, `dts-practice` xem có nhánh xử lý nào dựa vào mã `400` không.
  2. Cập nhật `MediaServiceTest`, `UploadServiceTest`, `MediaApiSecurityTest` và `docs/api-blueprint/contract_notes.md`.

## 2. Hardening tầng JPA Entity & Unique Index

* **Gắn `@SQLRestriction("deleted_at IS NULL")`** trên `Media`, `Storage`, `UploadPolicy` để mọi query mặc định tự lọc bản ghi đã soft-delete (tránh sai sót nếu thêm method mới trong Repository).
  * *Lưu ý:* Kiểm tra lại `AdminMediaReadinessService` và `AdminMediaStorageProofService` vì cả hai đang tự phân biệt `MEDIA_MISSING_OR_DELETED`.
* **Partial Unique Index** cho `storages(name)` (`WHERE deleted_at IS NULL`) qua migration Flyway `V8` nếu sau này có nghiệp vụ xóa mềm và tạo lại storage trùng tên.
