# QLC Android

Ứng dụng Android cho Quản Lý Cước WiFi (QLC).

## Mục tiêu
- WebView hiển thị ứng dụng QLC hiện có.
- Kết nối máy in nhiệt MPT-II qua Bluetooth Classic SPP.
- Gửi lệnh in ESC/POS từ Android native bridge.
- Giữ nguyên xác thực Wix và API Supabase hiện có; không nhúng khóa service-role vào ứng dụng.

## Trạng thái
Khởi tạo kho mã nguồn. Đây là dự án thử nghiệm; chưa phải bản APK phát hành và chưa xác nhận tương thích thực tế với máy in MPT-II.

## Android APK signing

The Android Actions workflow uses a persistent signing key when the repository Actions secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` are configured. Keep the keystore and passwords private and backed up.
