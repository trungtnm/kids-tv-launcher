# Kids TV Launcher

**Tiếng Việt** | [English](README.md)

Biến Android TV box trong phòng các bé thành một chiếc TV an toàn: bé chỉ thấy những
ứng dụng ba mẹ cho phép, xem đủ giờ thì TV tự khóa, và ba mẹ điều khiển mọi thứ từ
điện thoại.

Không cần root, không cần tài khoản hay dịch vụ bên ngoài. Mọi thứ chạy ngay trên box
và chỉ trong mạng Wi‑Fi nhà bạn.

## Ảnh màn hình

**Trên TV** (chụp từ box thật)

| Màn hình chính của một hồ sơ | Ứng dụng ngoài danh sách bị khóa |
|---|---|
| ![Màn hình chính](docs/screenshots/tv-home.jpg) | ![Ứng dụng bị khóa](docs/screenshots/tv-app-locked.jpg) |

| Đến giờ đi ngủ | Nhập mã PIN của ba mẹ |
|---|---|
| ![Giờ đi ngủ](docs/screenshots/tv-bedtime.jpg) | ![Nhập mã PIN](docs/screenshots/tv-pin.jpg) |

**Trên điện thoại** (trang quản lý dựng với dữ liệu mẫu)

| Điều khiển | Quản lý | Báo cáo |
|---|---|---|
| <img src="docs/screenshots/web-control.png" width="260" alt="Tab Điều khiển"> | <img src="docs/screenshots/web-manage.png" width="260" alt="Tab Quản lý"> | <img src="docs/screenshots/web-report.png" width="260" alt="Tab Báo cáo"> |

## Ứng dụng làm được gì

**Cho các bé**

- Màn hình chính đơn giản, chỉ có các ứng dụng của bé, không quảng cáo và không gợi ý nội dung.
- Mỗi bé một hồ sơ riêng với danh sách ứng dụng, số phút được xem mỗi ngày và giờ đi ngủ riêng.
- Khi hết giờ hoặc đến giờ ngủ, TV hiện một lời nhắn nhẹ nhàng thay vì tắt đột ngột.

**Cho ba mẹ**

- Mọi ứng dụng ngoài danh sách, kể cả Cài đặt và cửa hàng ứng dụng, đều cần mã PIN.
- Điều khiển từ điện thoại: tạm dừng TV, cho thêm giờ, tắt ứng dụng đang mở, mở nhanh một
  ứng dụng, phát một video YouTube, hẹn giờ tắt, tắt ngay và bật lại TV.
- Nhắn bé bằng giọng nói: ghi âm trên điện thoại, TV tạm dừng và phát lời nhắn.
- Xem hôm nay bé đã xem gì, bao lâu, và biểu đồ 7 ngày gần nhất.
- Có tiếng Việt và tiếng Anh, trên cả TV lẫn điện thoại.

## Cần chuẩn bị

- Một Android TV box chạy Android 9 trở lên.
- Điện thoại và box dùng chung mạng Wi‑Fi nhà.
- Một người rành máy tính cài giúp ứng dụng lên box. Việc này chỉ làm một lần, mất khoảng
  15 phút.

## Cài đặt

**1. Nhờ cài ứng dụng lên box**

Gửi cho người cài giúp đường dẫn tới trang
[Hướng dẫn phát triển](DEVELOPMENT.md#first-install-on-a-box). Ở đó có đủ các bước và file cài
đặt (trang viết bằng tiếng Anh). Khi họ làm xong, TV hiện màn hình "Tạo mã PIN cho ba mẹ".

**2. Tạo mã PIN**

Dùng remote nhập 4 đến 8 chữ số, bấm OK, rồi nhập lại lần nữa. Đừng để các bé thấy mã này.

**3. Mở trang quản lý trên điện thoại**

Trên TV, chọn nút "Ba mẹ" và nhập mã PIN: góc trên màn hình hiện một mã QR. Dùng camera
điện thoại quét mã đó, rồi nhập mã PIN trên điện thoại. Trên iPhone, bấm Chia sẻ → "Thêm
vào MH chính" để có biểu tượng như một ứng dụng. Từ lần sau bạn mở biểu tượng đó, không
cần quét lại.

**4. Thiết lập cho từng bé**

Vào tab **Quản lý**, chọn hồ sơ, rồi đặt tên, số phút mỗi ngày, giờ đi ngủ và bật các ứng
dụng bé được dùng. Bấm "Lưu thay đổi".

Muốn đổi ngôn ngữ, kéo xuống cuối tab **Quản lý** và chọn "Tiếng Việt" hoặc "English".
Lựa chọn này áp dụng cho cả màn hình TV và trang quản lý.

### Nên làm thêm

- **Chặn trang người lớn** trong mọi ứng dụng. Nhờ người cài giúp bật bộ lọc gia đình khi
  cài ứng dụng.
- **Gỡ trình duyệt, trình tải file và các kho ứng dụng lạ** khỏi box, vì đó là đường dẫn
  đến nội dung không phù hợp.
- **Dùng hồ sơ trẻ em trong YouTube** nếu bé còn nhỏ. Ứng dụng này quản lý việc bé được mở
  ứng dụng nào và trong bao lâu, chứ không lọc nội dung bên trong từng ứng dụng.

### Ghi âm lời nhắn thẳng bằng micro

Trình duyệt chỉ cho dùng micro khi điện thoại tin kết nối đến TV. Bạn cài chứng chỉ của TV
**một lần trên mỗi điện thoại** (khoảng 2 phút). Sau đó trang quản lý tự mở ở địa chỉ
`https://kidstv.local:8766`, kể cả khi bạn mở từ dấu trang cũ, và không hiện trang cảnh báo.

Trên điện thoại, mở tab **Điều khiển**, tìm mục "Nhắn bé bằng giọng nói" và bấm **Xem cách
cài**. Bạn cũng có thể vào thẳng `http://kidstv.local:8765/trust`.

**iPhone, iPad** (dùng Safari)

1. Bấm **Tải chứng chỉ của TV**, rồi chọn **Cho phép**.
2. Mở **Cài đặt**, bấm **Đã tải về hồ sơ** ở gần đầu trang, rồi bấm **Cài đặt** và nhập mật
   mã iPhone. Nếu không thấy, vào **Cài đặt chung → Quản lý VPN & thiết bị**.
3. Vào **Cài đặt chung → Giới thiệu**, kéo xuống cuối và bấm **Cài đặt tin cậy chứng nhận**
   (Certificate Trust Settings).
4. Bật công tắc cạnh tên **Kids TV**, rồi bấm **Tiếp tục**. Đừng bỏ qua bước này.
5. Quay lại Safari và bấm **Kiểm tra và mở trang quản lý**.

**Android** (dùng Chrome)

1. Bấm **Tải chứng chỉ của TV** để lưu file `kidstv-ca.crt`. Nếu Chrome báo không thể tải file
   xuống một cách an toàn, chọn **Giữ lại** (Keep). Nếu máy báo phải cài trong Cài đặt, bấm
   **Đóng**.
2. Mở **Cài đặt** và tìm từ khóa **chứng chỉ CA**. Đường đi thường là **Bảo mật và quyền riêng
   tư → Chế độ cài đặt bảo mật khác → Mã hoá và thông tin xác thực → Cài đặt chứng chỉ → Chứng
   chỉ CA**; tên mục khác nhau đôi chút giữa các hãng.
3. Bấm **Vẫn cài đặt**, rồi chọn file `kidstv-ca.crt` trong mục Tải xuống.
4. Quay lại Chrome và bấm **Kiểm tra và mở trang quản lý**.

Sau đó bạn nhập mã PIN thêm một lần, vì đây là địa chỉ mới. Nếu đã thêm trang vào màn hình
chính, hãy xóa biểu tượng cũ và thêm lại từ địa chỉ mới. Lần ghi âm đầu tiên, trình duyệt hỏi
quyền dùng micro; hãy chọn **Cho phép**.

Chứng chỉ này do chính TV tạo ra, chỉ có hiệu lực cho TV trong mạng nhà bạn và không dùng được
cho trang web nào trên Internet. Android có thể hiện thông báo "Mạng có thể bị giám sát"; đó là
thông báo chung cho mọi chứng chỉ tự cài. Muốn bỏ, bạn gỡ chứng chỉ trong phần Cài đặt của điện
thoại. Điện thoại chưa cài chứng chỉ vẫn dùng như cũ ở `http://kidstv.local:8765`.

### Giữ địa chỉ trang quản lý cố định

Trang quản lý có một địa chỉ không bao giờ đổi: **`http://kidstv.local:8765`**. Khi bạn
quét mã QR, điện thoại tự chuyển sang địa chỉ này nếu nó dùng được; bạn chỉ cần lưu dấu
trang hoặc thêm vào màn hình chính, lần sau mở lại là vào thẳng.

Địa chỉ này dùng được trên iPhone, iPad, máy Mac và điện thoại Android 12 trở lên. Nếu
sau khi quét mã mà thanh địa chỉ vẫn hiện dãy số như `192.168.1.18`, điện thoại của bạn
không hỗ trợ. Khi đó bạn có hai lựa chọn: quét lại mã QR mỗi khi dấu trang không mở được,
hoặc đặt IP tĩnh cho box một lần theo các bước dưới đây.

<details>
<summary>Đặt IP tĩnh cho box (chỉ cần với điện thoại Android cũ)</summary>

1. Trên TV, chọn "Ba mẹ", nhập mã PIN, rồi mở **Cài đặt** → **Mạng và Internet**.
2. Chọn mạng Wi‑Fi đang kết nối. Ghi lại dòng "Địa chỉ IP" có dạng `192.168.1.18`.
3. Kéo xuống chọn **Cài đặt IP** → **Tĩnh**, rồi nhập lần lượt:

   | Màn hình | Nhập gì |
   |---|---|
   | Địa chỉ IP | Giữ ba số đầu của địa chỉ ở bước 2, đổi số cuối thành `200`. Ví dụ: `192.168.1.200` |
   | Cổng | Giữ nguyên giá trị TV gợi ý, thường là `192.168.1.1` |
   | Độ dài tiền tố mạng | Giữ nguyên `24` |
   | DNS 1 | Nhập giống ô Cổng, ví dụ `192.168.1.1` |
   | DNS 2 | `1.1.1.3` |

4. Về màn hình chính và chọn "Khóa lại".
5. Trên điện thoại, mở `http://192.168.1.200:8765` (thay bằng địa chỉ bạn vừa đặt), nhập
   mã PIN, rồi lưu dấu trang hoặc thêm vào màn hình chính.

Vài lưu ý:

- Số cuối nên lớn, ví dụ `200`, để không trùng với thiết bị khác trong nhà. Nếu sau khi
  đặt mà box mất mạng, làm lại các bước trên với số khác, hoặc chọn **DHCP** để trở về
  như cũ.
- Thiết lập này gắn với mạng Wi‑Fi hiện tại. Khi đổi bộ phát Wi‑Fi hoặc đổi tên mạng, bạn
  cần đặt lại.
- Nếu bạn rành bộ phát Wi‑Fi, cách khác là vào trang quản trị của nó và gắn cố định địa
  chỉ cho box (thường gọi là "DHCP tĩnh" hoặc "Address reservation"). Khi đó không cần
  đổi gì trên box.

</details>

## Dùng hằng ngày

### Trên TV

- **Đổi hồ sơ:** chọn hình tròn ở góc trên bên phải, rồi chọn bé đang xem.
- **Chế độ ba mẹ:** chọn nút "Ba mẹ" và nhập mã PIN. Mọi ứng dụng mở khóa trong 15 phút và
  không tính vào giờ xem của bé. Chọn "Khóa lại" khi xong.
- **Khi TV bị khóa:** chọn "Ba mẹ mở khóa", nhập mã PIN, rồi chọn cho thêm 15, 30 hoặc
  60 phút.

### Trên điện thoại

| Tab | Dùng để |
|---|---|
| **Điều khiển** | Tạm dừng TV, cho thêm giờ, tắt hoặc mở ứng dụng, phát link YouTube, nhắn bé bằng giọng nói, đổi bé đang xem, hẹn giờ tắt, tắt ngay hoặc bật lại TV |
| **Quản lý** | Sửa hồ sơ của từng bé, chọn ứng dụng được phép, đổi mã PIN, đổi ngôn ngữ |
| **Báo cáo** | Xem hôm nay bé xem gì và thời gian xem trong 7 ngày |

Một vài mẹo:

- **Phát video YouTube:** trong ứng dụng YouTube trên điện thoại, bấm Chia sẻ → Sao chép
  đường liên kết, rồi dán vào ô "Dán link YouTube" và bấm "Phát".
- **Hẹn giờ tắt và "Tắt TV ngay":** TV đóng ứng dụng đang xem, tắt màn hình và dừng cho
  phép xem. Bé bật lại TV vẫn thấy màn hình tạm dừng, cho đến khi ba mẹ bấm "Cho xem tiếp"
  trên điện thoại hoặc mở khóa bằng mã PIN trên TV.
- **Nhắn bằng giọng nói:** bấm "Bấm để ghi âm", nói tối đa 60 giây, rồi bấm "Gửi lên TV". Nếu
  điện thoại chưa cài [chứng chỉ của TV](#ghi-âm-lời-nhắn-thẳng-bằng-micro), bấm "Ghi âm", nói,
  nghe lại rồi bấm "Phát trên TV".
  TV tạm dừng, phát lời nhắn, và 30 giây sau hiện nút "Xem tiếp" cho bé. Sau 3 phút không ai
  bấm thì TV tự tắt và dừng cho phép xem. Nếu nút "Ghi âm" không mở được máy ghi âm
  (thường gặp trên iPhone), hãy cài chứng chỉ, hoặc bấm "Chọn file hoặc quay video" và quay một video ngắn: TV chỉ phát phần
  tiếng.
- **Khóa việc đổi hồ sơ:** bật "Đổi hồ sơ trên TV cần mã PIN" trong tab Quản lý để bé nhỏ
  không tự chuyển sang hồ sơ của anh chị.

## Câu hỏi thường gặp

**Quên mã PIN thì làm sao?**
Ứng dụng phải được gỡ rồi cài lại; hãy nhờ người đã cài giúp. Mã PIN và toàn bộ hồ sơ sẽ
bị xóa, bạn thiết lập lại từ đầu.

**Điện thoại không mở được trang quản lý.**
Kiểm tra điện thoại đang dùng đúng Wi‑Fi nhà, không phải 4G. Nếu vẫn không được, địa chỉ
IP của box có thể đã đổi; quét lại mã QR trên TV rồi lưu lại dấu trang. Xem thêm mục
[Giữ địa chỉ trang quản lý cố định](#giữ-địa-chỉ-trang-quản-lý-cố-định).

**Ra ngoài có điều khiển được không?**
Không. Trang quản lý chỉ hoạt động khi điện thoại ở cùng mạng Wi‑Fi với box.

**Bấm "Bật TV" mà màn hình TV không sáng.**
Nút này đánh thức box. Chiếc TV có tự bật theo hay không tùy vào tính năng HDMI‑CEC của
TV; nếu không, hãy bật TV bằng remote của TV.

**Bé có vượt qua được không?**
Với trẻ nhỏ thì đây là rào chắn chắc chắn. Một đứa trẻ lớn rành công nghệ vẫn có thể khôi
phục cài đặt gốc của box bằng nút cứng, và việc đó xóa toàn bộ thiết lập.

**Cập nhật ứng dụng có mất dữ liệu không?**
Không. Bản mới giữ nguyên mã PIN, hồ sơ và thời gian đã xem.

**Muốn gỡ ứng dụng thì sao?**
Nhờ người đã cài giúp làm theo mục "Uninstall" trong
[Hướng dẫn phát triển](DEVELOPMENT.md#uninstall). Box trở lại màn hình chính gốc của Google.

## Lưu ý về an toàn

- Trang quản lý chỉ mã hóa kết nối trên điện thoại đã cài
  [chứng chỉ của TV](#ghi-âm-lời-nhắn-thẳng-bằng-micro), nên chỉ dùng trong mạng nhà. Đừng mở
  cổng 8765 và 8766 ra Internet.

## Dành cho người phát triển

Hướng dẫn dựng từ mã nguồn, kiến trúc và API nằm trong [DEVELOPMENT.md](DEVELOPMENT.md)
(tiếng Anh).
