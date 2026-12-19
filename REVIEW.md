# Vidensa 2.2.0 — خودبازبینی، انتقادها و پیشنهادها

> تاریخچه: Densa 2.0.0 ← Vidensa 2.1.0 (فارسی‌سازی) ← **Vidensa 2.2.0** (آچارکشی نهایی، versionCode 22)
> شناسهٔ بسته عوض شده (`com.vidensa.app`)؛ یعنی روی Densa قبلی **آپدیت نمی‌شود** و کنارش نصب می‌شود. اگر خواستید Densa را بعداً پاک کنید.

## ۱) تغییرات این نسخه (خلاصه)
- **نام جدید:** Vidensa / «Vidensa – Video Compressor».
- **رابط کاربری فارسی و راست‌به‌چپ** با فونت وزیرمتن. اعداد، درصدها، حجم‌ها و زمان‌ها با رقم فارسی نشان داده می‌شوند.
- **بخش نام دوزبانه است:** در صفحهٔ خوش‌آمد و منوی کناری «Vidensa / Video Compressor» و «ویدنسا – فشرده‌ساز ویدیو» کنار هم آمده‌اند.
- **زبان قابل تغییر است:** تنظیمات ← زبان ← فارسی/English. پیش‌فرض فارسی است.
- نام فایل‌ها، پوشه‌ها و آلبوم‌ها همان‌طور که هستند نمایش داده می‌شوند (رقم‌هایشان فارسی نمی‌شود).
- دو دور «آچارکشی» روی بک‌اند و فرانت‌اند انجام شد (جزئیات در جدول‌های پایین).

## ۲) بک‌اند — ایرادهایی که پیدا و رفع شد
| # | ایراد | رفع |
|---|---|---|
| B1 | در تلاش دوباره، همان فایل‌دیسکریپتور بسته‌شده استفاده می‌شد | برای هر تلاش، فایل دوباره باز می‌شود |
| B2 | اگر برنامه وسط کار کشته می‌شد، فایل نیمه‌کاره در مقصد می‌ماند | هنگام ادامهٔ صف، فایل‌های ناقص پاک و دوباره ساخته می‌شوند |
| B3 | فشرده‌سازی آلبوم مستقیم در Movies/Vidensa می‌ریخت | حالا در پوشهٔ «نام آلبوم (Vidensa)» ذخیره می‌شود |
| B6 | زدن «ادامه» وسط مکث گاهی بی‌اثر بود | اجرای مجدد با تأخیر کنترل‌شده |
| B11 | چرخش صفحه وسط صف، صفحه را از نو می‌ساخت | تغییر پیکربندی در صفحه‌های صف مدیریت می‌شود |
| B13 | فقط یک صفحه می‌توانست وضعیت صف را بشنود | فهرست شنونده‌ها (بنر خانه و صفحهٔ صف هم‌زمان) |
| — | ارسال فهرست بزرگ ویدیوها از طریق Intent ممکن بود کرش کند (TransactionTooLarge) | فقط نام آلبوم فرستاده می‌شود و فهرست دوباره خوانده می‌شود |
| — | فشرده‌سازی تکی و صف پوشه می‌توانستند هم‌زمان اجرا شوند | قفل «مشغول» در همهٔ مسیرهای شروع |
| — | شروع صف جدید، صف نیمه‌تمام قبلی را بی‌صدا پاک می‌کرد | قبلش تأیید گرفته می‌شود |
| — | اگر فضای گوشی کم بود، کار وسط راه شکست می‌خورد | قبل از شروع، فضای لازم تخمین زده می‌شود و هشدار داده می‌شود |
| — | دسترسی‌های SAF پوشه‌های قدیمی آزاد نمی‌شد | پس از جایگزینی صف آزاد می‌شوند |
| — | به‌روزرسانی شمارش اسکن بیش از حد UI را شلوغ می‌کرد | هر ۲۰ فایل یک‌بار |
| — | خروجی‌های قبلی Vidensa دوباره داخل صف آلبوم می‌رفتند | خروجی‌های خود برنامه کنار گذاشته می‌شوند |
| — | محدودیت زمان پس‌زمینهٔ اندروید ۱۵ صف را بی‌صدا متوقف می‌کرد | پیام «اندروید متوقف کرد؛ ادامه را بزنید» |

## ۳) فرانت‌اند — ایرادهایی که پیدا و رفع شد
| # | ایراد | رفع |
|---|---|---|
| F2 | صفحهٔ خالی (بدون ویدیو یا بدون دسترسی) فقط سفید/خالی بود | پیام + دکمهٔ «اجازهٔ دسترسی» یا «انتخاب پوشه» |
| F4 | انیمیشن صفحهٔ «در حال فشرده‌سازی» یک‌بار اجرا و تمام می‌شد | حلقهٔ تنفسی دائمی که درست متوقف می‌شود |
| F5 | آیکون‌ها برای TalkBack بی‌نام بودند | توضیح دسترس‌پذیری برای همه |
| F10 | کنترل صف فقط داخل برنامه بود | دکمه‌های «توقف/لغو» در اعلان |
| — | صفحهٔ صف زمان باقی‌مانده نداشت | «حدود N دقیقه مانده» |
| — | فایل‌های ناموفق را نمی‌شد دوباره امتحان کرد | دکمهٔ «تلاش دوباره (N)» + منوی هر ردیف (رد کردن، باز کردن، علت خطا) |
| — | بنر صفحهٔ خانه وضعیت زنده نشان نمی‌داد | درصد و شمارنده به‌صورت زنده |
| — | جداکنندهٔ «·» کنار رقم فارسی شبیه صفر (۰) دیده می‌شد | در فارسی «•» استفاده می‌شود |
| — | ترتیب متن‌های ترکیبی (مثل «Day 2 · ۴۸۸ مگابایت») در راست‌به‌چپ به‌هم می‌ریخت | جهت پاراگراف برای هر متن فارسی اجباراً RTL است |
| — | آیکون‌های جهت‌دار (بازگشت و فلش) در RTL برعکس بودند | آینه می‌شوند |

## ۴) آچارکشی نهایی (2.2.0)
| حوزه | کار انجام‌شده |
|---|---|
| انتشار | بیلد **Release** واقعی: غیرقابل‌دیباگ، امضاشده با کلید اختصاصی Vidensa (RSA-4096، اعتبار ۱۰۰ ساله) به‌جای کلید عمومی دیباگ |
| کیفیت کد | اجرای **Android Lint**: ۲ خطا به صفر رسید (ثابت‌های جهت کشو، کلاس متن سفارشی بر پایهٔ AppCompat)؛ هشدارهای باقی‌مانده یا عمدی‌اند یا مثبت کاذب (جدول پایین) |
| پشتیبان‌گیری | قوانین Data Extraction برای اندروید ۱۲ به بالا: صف و دسترسی‌های پوشه به گوشی دیگر منتقل نمی‌شوند (چون آن‌جا معتبر نیستند) |
| راست‌به‌چپ | نام فایل، پوشه و آلبوم داخل جملهٔ فارسی **ایزوله** شد (Unicode FSI/PDI)؛ ترتیب «پوشهٔ نیمه‌تمام • Trip 2026 — ۳ از ۸» دیگر به‌هم نمی‌ریزد و رقم‌های نام‌ها دست نمی‌خورند |
| فونت | وزیرمتن روی تب‌ها و فهرست گزینه‌های پنجره‌ها هم اعمال شد |
| دسترس‌پذیری | توضیح آیکون‌ها برای TalkBack فارسی شد (بازگشت، منو، مرتب‌سازی، …) |
| اعلان‌ها | اگر اعلان‌ها خاموش باشد، صفحهٔ «فشرده‌سازی پوشه» هشدار می‌دهد و مستقیم به تنظیمات اعلان می‌برد |
| آزمون خودکار ترجمه | رندر ۱۶ صفحه (۱۴ فارسی + ۲ انگلیسی) و استخراج همهٔ متن‌های نمایش‌داده‌شده؛ **هیچ متن انگلیسیِ ترجمه‌نشده‌ای** پیدا نشد. حالت انگلیسی هم سالم است |
| آزمون واحد | ۱۹ تست، همه موفق (شامل تست ایزوله‌سازی نام‌ها) |
| قالب‌بندی عدد | بررسی شد: همهٔ فرمان‌های FFmpeg با Locale.US ساخته می‌شوند؛ گوشی با زبان فارسی/عربی دستور خراب نمی‌سازد |

**هشدارهای Lint که عمداً باقی ماندند:** `SetTextI18n` (۲۴ مورد؛ ترجمه از لایهٔ L انجام می‌شود، نه strings.xml)، `GradleDependency` (به‌روزرسانی کتابخانه‌ها بدون تست روی گوشی ریسک دارد)، `Recycle`/`ClickableViewAccessibility` (مثبت کاذب: Cursor با try-with-resources بسته می‌شود و کلیک از لمس عبور می‌کند)، `LockedOrientation` (صفحهٔ فشرده‌سازی عمداً عمودی است)، `ChromeOsAbiSupport` (فقط arm64 برای کم کردن حجم).

## ۵) پیشنهادهای باقی‌مانده (هنوز انجام نشده)
1. **تست روی گوشی واقعی:** همهٔ تست‌ها روی شبیه‌ساز JVM (Robolectric) و انکود واقعی FFmpeg انجام شده است. نصب و تست روی یک گوشی واقعی، مخصوصاً سامسونگ و شیائومی با محدودیت باتری، هنوز لازم است.
2. **تخمین حجم خروجی** کنار هر گزینهٔ کیفیت: عمداً انجام نشد. فشرده‌سازی با CRF است و حجم نهایی به محتوای ویدیو بستگی دارد، پس عدد تخمینی می‌توانست تا چند برابر خطا داشته باشد. راه درست: یک پیش‌فشرده‌سازی سه‌ثانیه‌ای و برون‌یابی (مثل پیش‌نمایش فعلی).
3. **حجم APK (حدود ۵۳ مگابایت)** عمدتاً از FFmpeg است. با یک بیلد سبک‌تر FFmpeg (فقط H.264/AAC) می‌شود حدود ۶۰٪ کمش کرد.
4. **گزینهٔ HEVC (H.265)** برای فایل‌های کوچک‌تر در گوشی‌هایی که پشتیبانی می‌کنند.
5. **ترجمهٔ متن‌های سیستمی** (مثل انتخاب‌گر فایل اندروید) به زبان گوشی بستگی دارد و دست برنامه نیست.

## ۶) آزمون‌ها
- ۱۹ تست واحد، همه موفق: برابری با Proton (۲۱٬۰۵۶ حالت)، Policy، برنامه‌ریز صف (شامل بازیابی بعد از کرش) و لایهٔ فارسی (ترجمه، رقم‌ها، دست‌نخوردن نام فایل).
- رندر ۱۶ صفحه (فارسی و انگلیسی) و بررسی خودکار متن‌های ترجمه‌نشده.
- Android Lint: صفر خطا.

## Reliability hardening (current branch changes)

- Queue persistence now uses Android `AtomicFile`, synchronizes the file descriptor before commit, and reports save failures. The batch worker refuses to start encoding/copying an item when its output URI cannot first be persisted. Queue corruption is surfaced rather than silently treated as an empty queue.
- Album output is not marked successful until `IS_PENDING=0` is confirmed either by an updated row count or by reading the persisted row state. A publication failure is marked failed instead of `DONE`.
- The queue now persists an `outputReady` checkpoint after a successful encode and before publication. On restart, the worker verifies and republishes that output instead of encoding the same item again; failed publication can be retried without re-encoding. Unknown/zero output size is not counted as a successful compression.
- Release packaging no longer falls back to the debug signing key; APK/AAB packaging requires the configured private keystore.
- Full FFmpeg commands and media-path-bearing failure logs are now debug-build-only; release logs use concise failure categories.
- Single-file fallback output now uses the correct MediaStore MIME and `IS_PENDING` protocol. Its output URI and completion checkpoint are persisted: a crash mid-encode discards the pending row and retries, while a crash after encode resumes publication without re-encoding. A failed publication can be retried from the result screen. Success depends on a verifiable positive byte count; URI-backed results work for playback, sharing, compare, thumbnails, and deletion.
- If a new single-file compression is requested while a prior output is waiting for publication, the prior output is retried first. The app now explicitly tells the user that the new request was not queued and must be started again; it no longer suggests that it will resume automatically.
- Single-file setup and completion work (MediaStore insertion, provider queries, metadata, cleanup and retry decisions) now runs on a serial background executor; UI callbacks are marshalled back to the main thread. The delayed cancel guard is tied to both the canceled FFmpeg session and a monotonically increasing job generation, so it cannot stop a newer job even during the brief gap before its FFmpeg session ID is assigned.
- Batch queue loading and interrupted-output cleanup were moved off the main thread, and progress updates now use a precomputed item-index map rather than searching the entire queue each time.

Validation caveat: all 42 Java source files parse successfully with a Java syntax parser, and `git diff --check` passes. This workspace has no Java/JDK executable, so Gradle tests, Lint, and APK packaging could not be rerun here. These changes still require build verification and fault-injection/device testing, especially AtomicFile recovery, MediaStore publication returning zero/throwing, URI sharing on Android 10+, and interrupted queue recovery.
