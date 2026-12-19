# MochiTube (Android)

Ứng dụng Android gọn nhẹ để xem YouTube không quảng cáo, hỗ trợ phát nền khi tắt màn hình và Hình trong hình (PiP).

## Tính năng đã tích hợp
- **Chặn quảng cáo 2 lớp:** Chặn tên miền quảng cáo ở tầng mạng + tự động ẩn banner và bỏ qua video quảng cáo.
- **Phát nền khi tắt màn hình:** Dùng `BackgroundWebView` kết hợp `Foreground Service` giúp nhạc không bị dừng khi khóa máy hoặc chuyển app.
- **Hình trong hình (Picture-in-Picture):** Tự thu nhỏ video khi bấm nút Home (Android 8+).
- **Hỗ trợ Toàn màn hình (Fullscreen)** mượt mà.
- **Tự động build file `.apk` trên GitHub Actions:** Không cần cài Android Studio hay máy tính.

## Cách build ra file `.apk` bằng GitHub (làm trực tiếp trên điện thoại)
1. Tạo một repository mới trên GitHub có sẵn file `README.md`.
2. Đưa toàn bộ mã nguồn lên nhánh `main` và tạo workflow `.github/workflows/build-apk.yml`.
3. Vào tab **Actions** -> chờ workflow **Build MochiTube APK** chạy xong (dấu tích xanh).
4. Kéo xuống mục **Artifacts** -> tải **`MochiTube-APK`**, giải nén lấy `app-debug.apk` và cài lên máy Android.
