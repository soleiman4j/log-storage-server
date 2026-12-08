<div dir="rtl">

# سرور ذخیره‌سازی و بازیابی لاگ (Log Storage Server)

یک سرویس متمرکز و مقیاس‌پذیر برای جمع‌آوری، ذخیره‌سازی و جستجوی لاگ‌های سری‌زمانی (Time-Series) از چندین سرور راه‌دور، که با **Java 25**، **Spring Boot** و **PostgreSQL** پیاده‌سازی شده است. این سیستم لاگ‌ها را به صورت دسته‌ای دریافت می‌کند، در جدول‌های پارتیشن‌بندی‌شده روزانه ذخیره می‌سازد، از ثبت رکوردهای تکراری جلوگیری می‌کند و امکان بازیابی سریع بر اساس بازه زمانی و سایر فیلترها را فراهم می‌آورد.

---

## ۱. معماری سیستم و تصمیم‌های کلیدی طراحی

### نمای کلی معماری

<div dir="ltr">

```text
Remote Servers ──(POST /api/v1/logs)──▶ IngestionController ──▶ IngestionService ──▶ JdbcLogRepository ──▶ PostgreSQL (Partitioned `logs`)
                                                                                                                  ▲
Clients / Ops  ──(GET  /api/v1/logs)──▶ QueryController     ──▶ QueryService     ──▶ JdbcLogRepository ───────────┘
                                                                                                                  ▲
                                                                PartitionManager (@Scheduled + Advisory Lock) ────┘
```

</div>

ساختار پروژه بر اساس جداسازی لایه‌ها طراحی شده است:

* **لایه `api`**: کنترلرهای REST (`IngestionController` و `QueryController`)، مدل‌های ورودی و خروجی (`IngestRequest` و `LogResponse`) و مدیریت متمرکز خطاها (`ApiExceptionHandler`).
* **لایه `application`**: منطق کاربردی و محدودیت‌های کنترلی (`IngestionService` و `QueryService`).
* **لایه `domain`**: مدل‌های هسته (`LogEntry`، `LogLevel`، `TimeRange` و `IngestionResult`) و استثناهای دامنه (`PartitionNotFoundException`).
* **لایه `infrastructure`**: لایه دسترسی به داده (`JdbcLogRepository`)، مدیریت خودکار پارتیشن‌ها (`PartitionManager`)، تولید هش SHA-256 (`Hashing`) و پیکربندی (`AppConfig`).

### تصمیم‌های کلیدی طراحی

1. **پارتیشن‌بندی اعلانی بر اساس بازه زمانی در PostgreSQL (`PARTITION BY RANGE (ts)`):**
    * ماهیت داده‌های لاگ سری‌زمانی است. پارتیشن‌بندی جدول `logs` به صورت روزانه بر مبنای UTC (`logs_YYYY_MM_DD`) باعث می‌شود در هنگام جستجو، مکانیزم **Partition Pruning** فعال شود و PostgreSQL تنها پارتیشن‌های مرتبط با بازه زمانی درخواستی را بررسی کند.
    * همچنین پارتیشن‌بندی روزانه مدیریت نگهداری داده‌ها (Retention) در آینده را بسیار ساده و کم‌هزینه می‌کند؛ به‌طوری‌که می‌توان پارتیشن‌های قدیمی را با دستور `DROP TABLE` به‌جای عملیات سنگین `DELETE` حذف کرد.

2. **مدیریت خودکار پارتیشن‌ها با قفل توزیع‌شده (`PartitionManager`):**
    * یک زمان‌بند (`@Scheduled`) هر ۱۵ دقیقه (`PT15M`) اجرا می‌شود و پارتیشن‌های روزانه را در یک پنجره زمانی قابل تنظیم (`past-days: 7` تا `future-days: 3` نسبت به تاریخ روز UTC) از پیش ایجاد می‌کند.
    * برای جلوگیری از تداخل و Race Condition هنگام اجرای هم‌زمان چند نمونه (Instance) از سرویس، از قفل سطح تراکنش PostgreSQL یعنی `pg_try_advisory_xact_lock` استفاده شده است.
    * اگر لاگی با زمان خارج از پنجره پارتیشن‌های فعال ارسال شود، سیستم به صورت کنترل‌شده با خطای `PartitionNotFoundException` (`partition_not_found`) پاسخ می‌دهد.

3. **دریافت دسته‌ای (Batch Ingestion) و جلوگیری از تکرار (Idempotency):**
    * سرورهای فرستنده می‌توانند در هر درخواست تا ۱٬۰۰۰ خط لاگ ارسال کنند. کلاس `JdbcLogRepository` داده‌ها را به دسته‌های کوچک‌تر (`logstorage.ingest.batch-size: 500`) تقسیم کرده و با `jdbc.batchUpdate` در دیتابیس ثبت می‌کند تا سربار شبکه و تراکنش به حداقل برسد.
    * برای هر پیام لاگ یک هش **SHA-256** (`message_hash`) محاسبه می‌شود و با ترکیب محدودیت یکتایی `(server_id, ts, level, message_hash)` و دستور `ON CONFLICT ... DO NOTHING`، ارسال مجدد لاگ‌ها در اثر Retry شبکه باعث ایجاد رکورد تکراری نخواهد شد.

4. **ایندکس‌گذاری ترکیبی و ترتیب قطعی خروجی:**
    * علاوه بر پارتیشن‌بندی روی `ts`، ایندکس‌های ترکیبی B-Tree شامل `(server_id, ts DESC)` و `(level, ts DESC)` برای تسریع رایج‌ترین الگوهای جستجو ایجاد شده‌اند.
    * نتایج جستجو با ترتیب قطعی `ORDER BY ts DESC, id DESC` بازگردانده می‌شوند تا لاگ‌های هم‌زمان نیز ترتیب پایدار داشته باشند.

5. **محدودیت‌های محافظتی در جستجو (Query Guardrails):**
    * پارامترهای `from` و `to` اجباری هستند، حداکثر بازه زمانی قابل جستجو به **۷ روز** محدود شده و مقدار `limit` بین **۱ تا ۵٬۰۰۰** (پیش‌فرض `1000`) کنترل می‌شود تا از اسکن‌های سنگین و مصرف بیش‌ازحد حافظه جلوگیری شود.

### محدودیت‌های فعلی و مسیر توسعه در مقیاس Production

* **جستجوی متنی (پارامتر `q`):** در نسخه فعلی فیلتر کلیدواژه با `message ILIKE '%keyword%'` پیاده‌سازی شده است. به دلیل وجود Wildcard در ابتدای رشته، PostgreSQL نمی‌تواند از ایندکس معمولی B-Tree استفاده کند و پارتیشن‌های بازه زمانی را اسکن می‌کند. در محیط Production با حجم بسیار بالا، می‌توان این بخش را با ایندکس `GIN` و افزونه `pg_trgm` یا انتقال جستجوی متنی به **OpenSearch** یا **Elasticsearch** ارتقا داد.
* **ثبت هم‌زمان (Synchronous Ingestion):** در حال حاضر `POST /api/v1/logs` داده‌ها را مستقیماً در چرخه درخواست HTTP در دیتابیس می‌نویسد (`201 Created`). برای تحمل پیک‌های بسیار شدید ترافیک یا زمان‌های نگهداری دیتابیس، قرار دادن یک صف پیام پایدار مانند **Apache Kafka** بین لایه دریافت و ذخیره‌سازی پیشنهاد می‌شود.

---

## ۲. راهنمای ساخت، اجرا و تست

### پیش‌نیازها

* **Docker** و **Docker Compose** (برای اجرای کانتینری سرویس و دیتابیس و همچنین اجرای تست‌های یکپارچه Testcontainers)
* **Java 25** (در صورت اجرای مستقیم با Maven؛ فایل اجرایی Maven Wrapper یعنی `./mvnw` در مخزن موجود است)

### پیکربندی متغیرهای محیطی (`.env`)

پیش از اجرای پروژه، یک کپی از فایل `.env.example` با نام `.env` بسازید:

<div dir="ltr">

```bash
cp .env.example .env
```

</div>

محتوای پیش‌فرض `.env.example`:

<div dir="ltr">

```env
APP_PORT=8080
POSTGRES_PORT=5432
POSTGRES_DB=logs
POSTGRES_USER=logs
POSTGRES_PASSWORD=logs
```

</div>

> **نکته درباره `POSTGRES_HOST` در اجرای Docker Compose در برابر اجرای محلی (Local):**
> * در فایل `docker-compose.yml`، مقدار `POSTGRES_HOST: db` به صورت صریح برای سرویس `app` تنظیم شده است تا کانتینر برنامه از طریق شبکه داخلی داکر به سرویس دیتابیس (`db`) متصل شود.
> * اگر قصد دارید برنامه را **مستقیماً روی سیستم خودتان** (بدون داکر برای اپلیکیشن) اجرا کنید، متغیر محیطی `POSTGRES_HOST=localhost` را تنظیم نمایید تا برنامه به دیتابیس محلی متصل شود.

### اجرای کامل سیستم با Docker Compose (روش پیشنهادی)

برای ساخت ایمیج برنامه و بالا آوردن هم‌زمان PostgreSQL و سرور لاگ:

<div dir="ltr">

```bash
docker compose up --build
```

</div>

پس از اجرا، سرویس روی آدرس `http://localhost:8080` (یا پورت تنظیم‌شده در `APP_PORT`) در دسترس خواهد بود. برای متوقف کردن سرویس‌ها:

<div dir="ltr">

```bash
docker compose down
```

</div>

### ساخت و اجرای تست‌ها

مجموعه تست‌ها شامل تست‌های واحد (Unit Tests) و تست‌های یکپارچه کامل (Integration Tests) با **Testcontainers** است. پیش از اجرا از فعال بودن Docker روی سیستم اطمینان حاصل کنید.

* **اجرای تست‌های واحد:**

<div dir="ltr">

```bash
./mvnw test
```

</div>

* **اجرای کامل تست‌های واحد و یکپارچه (`*IT`):**

<div dir="ltr">

```bash
./mvnw verify
```

</div>

* **ساخت فایل اجرایی JAR بدون اجرای تست‌ها:**

<div dir="ltr">

```bash
./mvnw clean package -DskipTests
```

</div>

---

## ۳. راهنمای استفاده از API (مثال‌های کاربردی)

### ۱. ارسال لاگ (`POST /api/v1/logs`)

یک دسته از لاگ‌های مربوط به یک `serverId` مشخص را دریافت و ذخیره می‌کند. زمان لاگ‌ها باید در قالب ISO-8601 UTC و در بازه پارتیشن‌های فعال (به‌طور پیش‌فرض از ۷ روز قبل تا ۳ روز آینده نسبت به امروز) باشد.

**نمونه درخواست:**

<div dir="ltr">

```bash
curl -i -X POST http://localhost:8080/api/v1/logs \
  -H "Content-Type: application/json" \
  -d '{
    "serverId": "payment-service-01",
    "logs": [
      {
        "timestamp": "2026-12-08T10:15:20Z",
        "level": "INFO",
        "message": "Payment processed successfully orderId=98412"
      },
      {
        "timestamp": "2026-12-08T10:15:25Z",
        "level": "ERROR",
        "message": "Gateway timeout while authorizing orderId=98413"
      }
    ]
  }'
```

</div>

**پاسخ موفق (`201 Created`):**

<div dir="ltr">

```json
{
  "created": 2
}
```

</div>

### ۲. جستجو و بازیابی لاگ‌ها (`GET /api/v1/logs`)

لاگ‌های ثبت‌شده را در بازه زمانی `[from, to)` (حداکثر ۷ روز) و به ترتیب جدیدترین به قدیمی‌ترین (`ts DESC, id DESC`) برمی‌گرداند.

**پارامترهای Query:**

| نام پارامتر | وضعیت | توضیحات |
| :--- | :--- | :--- |
| `from` | اجباری | شروع بازه زمانی (شامل خود این لحظه، فرمت ISO-8601 UTC مانند `2026-12-08T00:00:00Z`) |
| `to` | اجباری | پایان بازه زمانی (غیرشامل، فرمت ISO-8601 UTC مانند `2026-12-09T00:00:00Z`) |
| `serverId` | اختیاری | فیلتر بر اساس شناسه دقیق سرور |
| `level` | اختیاری | فیلتر بر اساس سطح لاگ (`TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR`, `FATAL`) |
| `q` | اختیاری | جستجوی زیررشته‌ای بدون حساسیت به حروف بزرگ و کوچک در متن `message` |
| `limit` | اختیاری | حداکثر تعداد رکوردهای خروجی (بین `1` تا `5000`، پیش‌فرض `1000`) |

**نمونه درخواست:**

<div dir="ltr">

```bash
curl -s "http://localhost:8080/api/v1/logs?from=2026-12-08T00:00:00Z&to=2026-12-09T00:00:00Z&serverId=payment-service-01&level=ERROR&q=timeout&limit=100"
```

</div>

**پاسخ موفق (`200 OK`):**

<div dir="ltr">

```json
[
  {
    "id": 2,
    "serverId": "payment-service-01",
    "timestamp": "2026-12-08T10:15:25Z",
    "level": "ERROR",
    "message": "Gateway timeout while authorizing orderId=98413"
  }
]
```

</div>

</div>