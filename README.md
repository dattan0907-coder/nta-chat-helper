# NTA Chat AI (Android 14)

App dịch nổi siêu nhẹ cho game **Ninety Thousand Acres** (màn hình dọc, Samsung A23 / Android 14).
- Đọc ngữ cảnh khung chat bằng ảnh nén nhẹ qua Gemini API (không chạy OCR trên máy → không tốn RAM/pin).
- Hỗ trợ phương án (b): gõ tiếng Việt thẳng vào ô chat game → chạm nút nổi để tự thay thế bằng câu bản địa (Anh / Trung Giản thể / Đài Loan Phồn thể), tự fallback sang Clipboard nếu game chặn ghi đè.
- Hỗ trợ nhấn giữ nút nổi để mở bảng nhập nhanh, đổi ngôn ngữ hoặc bấm **Đọc khung chat** (dịch nhanh đoạn chat nước ngoài sang tiếng Việt).

## Cách build ra file `.apk` bằng GitHub Actions (không cần cài Android Studio)
1. Tạo 1 repository mới trên GitHub (Public hoặc Private đều được).
2. Giải nén `GameChatTranslator.zip` và đẩy toàn bộ file lên nhánh `main` (đảm bảo giữ nguyên thư mục `.github/workflows/build.yml`).
3. Vào tab **Actions** trên GitHub → chọn workflow **Build Android Debug APK** (chờ ~2–3 phút).
4. Bấm vào run vừa xanh → kéo xuống mục **Artifacts** → tải **GameChatTranslator-debug-apk** → giải nén lấy `app-debug.apk` cài lên Samsung A23.

## Cách cài & dùng trên Samsung A23 (One UI 6.1 / Android 14)
1. Lấy API Key miễn phí tại Google AI Studio (`aistudio.google.com`) và dán vào ô **Gemini API Key** trong app.
2. Ô **Model ID** để mặc định `gemini-2.5-flash` (sau này muốn đổi sang model mới như Gemini 4 chỉ cần gõ mã model mới vào ô này, không cần build lại APK).
3. Bật 2 quyền: **Hiển thị trên ứng dụng khác** và **Hỗ trợ (Accessibility → Ứng dụng đã cài đặt → NTA Chat AI)**.
4. Bấm **Bật nút nổi & Chụp ngữ cảnh** → khi hộp thoại Android 14 hiện lên, chọn **Toàn bộ màn hình** → **Bắt đầu ngay**.
