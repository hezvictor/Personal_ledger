from __future__ import annotations

import calendar
import csv
import json
import random
import sqlite3
import zipfile
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SAMPLE_DIR = ROOT / "sample-data"
DB_PATH = SAMPLE_DIR / "finance_assistant.db"
ZIP_PATH = SAMPLE_DIR / "finance_assistant_sample_backup.zip"
PREVIEW_CSV_PATH = SAMPLE_DIR / "finance_assistant_sample_preview.csv"
SUMMARY_PATH = SAMPLE_DIR / "finance_assistant_sample_summary.json"
GUIDE_PATH = SAMPLE_DIR / "sample_data_import_guide.md"

IDENTITY_HASH_V1 = "13f2f38beea8ab29e8169aabdcb65dbb"
RNG = random.Random(20260511)


@dataclass(frozen=True)
class CategorySeed:
    name: str
    type: str
    icon: str
    sort_order: int
    is_default: bool


DEFAULT_CATEGORIES = [
    CategorySeed("餐饮", "EXPENSE", "restaurant", 1, True),
    CategorySeed("交通", "EXPENSE", "directions_bus", 2, True),
    CategorySeed("购物", "EXPENSE", "shopping_bag", 3, True),
    CategorySeed("居住", "EXPENSE", "home", 4, True),
    CategorySeed("娱乐", "EXPENSE", "sports_esports", 5, True),
    CategorySeed("医疗", "EXPENSE", "medical_services", 6, True),
    CategorySeed("教育", "EXPENSE", "school", 7, True),
    CategorySeed("人情", "EXPENSE", "volunteer_activism", 8, True),
    CategorySeed("其他支出", "EXPENSE", "category", 99, True),
    CategorySeed("工资", "INCOME", "payments", 1, True),
    CategorySeed("奖金", "INCOME", "workspace_premium", 2, True),
    CategorySeed("投资", "INCOME", "trending_up", 3, True),
    CategorySeed("其他收入", "INCOME", "category", 99, True),
]

CUSTOM_CATEGORIES = [
    CategorySeed("宠物", "EXPENSE", "pets", 20, False),
    CategorySeed("旅行", "EXPENSE", "flight", 21, False),
    CategorySeed("数码", "EXPENSE", "devices", 22, False),
    CategorySeed("露营", "EXPENSE", "terrain", 23, False),  # deliberately unused
    CategorySeed("副业", "INCOME", "work", 20, False),
    CategorySeed("报销", "INCOME", "receipt_long", 21, False),
]

ALL_CATEGORIES = DEFAULT_CATEGORIES + CUSTOM_CATEGORIES
YEAR_MONTHS = [
    "2025-06",
    "2025-07",
    "2025-08",
    "2025-09",
    "2025-10",
    "2025-11",
    "2025-12",
    "2026-01",
    "2026-02",
    "2026-03",
    "2026-04",
    "2026-05",
]


def month_millis(year_month: str, day: int, hour: int = 12, minute: int = 0) -> int:
    year, month = map(int, year_month.split("-"))
    return int(datetime(year, month, day, hour, minute).timestamp() * 1000)


def amount_cent(value: float) -> int:
    return int(round(value * 100))


def build_schema(conn: sqlite3.Connection) -> None:
    cur = conn.cursor()
    cur.executescript(
        """
        PRAGMA journal_mode=DELETE;
        PRAGMA synchronous=FULL;
        CREATE TABLE categories (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          name TEXT NOT NULL,
          type TEXT NOT NULL,
          icon TEXT NOT NULL,
          isDefault INTEGER NOT NULL,
          isActive INTEGER NOT NULL,
          sortOrder INTEGER NOT NULL
        );

        CREATE TABLE transactions (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          type TEXT NOT NULL,
          amountInCent INTEGER NOT NULL,
          categoryId INTEGER NOT NULL,
          dateMillis INTEGER NOT NULL,
          note TEXT NOT NULL,
          createdAt INTEGER NOT NULL,
          updatedAt INTEGER NOT NULL,
          FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE RESTRICT
        );

        CREATE TABLE budgets (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          yearMonth TEXT NOT NULL,
          categoryId INTEGER,
          amountInCent INTEGER NOT NULL,
          createdAt INTEGER NOT NULL,
          updatedAt INTEGER NOT NULL
        );

        CREATE TABLE feedback_samples (
          id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          noteNormalized TEXT NOT NULL,
          predictedCategoryId INTEGER,
          selectedCategoryId INTEGER NOT NULL,
          count INTEGER NOT NULL,
          lastUsed INTEGER NOT NULL
        );

        CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);

        CREATE UNIQUE INDEX index_budgets_yearMonth_categoryId ON budgets(yearMonth, categoryId);
        CREATE UNIQUE INDEX index_feedback_samples_noteNormalized_selectedCategoryId
          ON feedback_samples(noteNormalized, selectedCategoryId);
        CREATE INDEX index_transactions_categoryId ON transactions(categoryId);
        CREATE INDEX index_transactions_dateMillis ON transactions(dateMillis);
        """
    )
    cur.execute("INSERT INTO room_master_table (id, identity_hash) VALUES (42, ?)", (IDENTITY_HASH_V1,))
    cur.execute("PRAGMA user_version = 1")
    conn.commit()


def seed_categories(conn: sqlite3.Connection) -> dict[str, int]:
    cur = conn.cursor()
    category_ids: dict[str, int] = {}
    for category in ALL_CATEGORIES:
        cur.execute(
            """
            INSERT INTO categories (name, type, icon, isDefault, isActive, sortOrder)
            VALUES (?, ?, ?, ?, 1, ?)
            """,
            (category.name, category.type, category.icon, 1 if category.is_default else 0, category.sort_order),
        )
        category_ids[category.name] = cur.lastrowid
    conn.commit()
    return category_ids


def insert_transaction(
    cur: sqlite3.Cursor,
    *,
    tx_type: str,
    amount: float,
    category_id: int,
    date_millis: int,
    note: str,
) -> None:
    cur.execute(
        """
        INSERT INTO transactions (type, amountInCent, categoryId, dateMillis, note, createdAt, updatedAt)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        (
            tx_type,
            amount_cent(amount),
            category_id,
            date_millis,
            note,
            date_millis,
            date_millis,
        ),
    )


def generate_transactions(conn: sqlite3.Connection, category_ids: dict[str, int]) -> list[tuple[str, float, str, str, str]]:
    cur = conn.cursor()
    preview_rows: list[tuple[str, float, str, str, str]] = []

    for index, year_month in enumerate(YEAR_MONTHS):
        year, month = map(int, year_month.split("-"))
        _, days_in_month = calendar.monthrange(year, month)
        salary = 12500 + index * 120
        investment = 320 + (index % 4) * 55
        side_hustle = 1800 + (index % 3) * 350

        income_rows = [
            ("工资", salary, 5, "月度工资"),
            ("投资", investment, 18, "基金分红"),
            ("副业", side_hustle, 22, "设计接单"),
        ]
        if month in (9, 2):
            income_rows.append(("其他收入", 380 + index * 12, 26, "闲置转卖"))
        if month in (8, 12, 1, 5):
            income_rows.append(("奖金", 2600 + index * 30, 15, "绩效奖金"))
        if month in (7, 10, 12, 3):
            income_rows.append(("报销", 240 + index * 10, 20, "差旅报销"))

        for category_name, amount, day, note in income_rows:
            millis = month_millis(year_month, min(day, days_in_month), 9, 30)
            insert_transaction(
                cur,
                tx_type="INCOME",
                amount=amount,
                category_id=category_ids[category_name],
                date_millis=millis,
                note=note,
            )
            preview_rows.append(("收入", amount, category_name, datetime.fromtimestamp(millis / 1000).strftime("%Y-%m-%d"), note))

        for day in range(1, days_in_month + 1):
            insert_transaction(
                cur,
                tx_type="EXPENSE",
                amount=12 + (day % 4) * 3 + RNG.uniform(0.0, 2.0),
                category_id=category_ids["餐饮"],
                date_millis=month_millis(year_month, day, 8, 10),
                note="早餐豆浆油条",
            )
            if day not in (6, 13, 20, 27):
                insert_transaction(
                    cur,
                    tx_type="EXPENSE",
                    amount=26 + (day % 5) * 4 + RNG.uniform(0.0, 3.5),
                    category_id=category_ids["餐饮"],
                    date_millis=month_millis(year_month, day, 12, 20),
                    note="午餐工作餐",
                )
            if day % 3 == 0:
                insert_transaction(
                    cur,
                    tx_type="EXPENSE",
                    amount=6 + (day % 2) * 2 + RNG.uniform(0.0, 1.0),
                    category_id=category_ids["交通"],
                    date_millis=month_millis(year_month, day, 18, 30),
                    note="地铁通勤",
                )
            if day in (2, 12, 22):
                insert_transaction(
                    cur,
                    tx_type="EXPENSE",
                    amount=68 + day,
                    category_id=category_ids["购物"],
                    date_millis=month_millis(year_month, day, 20, 15),
                    note="日用品补货",
                )

        fixed_expenses = [
            ("居住", 3200 + index * 15, 3, "房租"),
            ("居住", 280 + (index % 4) * 20, 8, "水电燃气"),
            ("居住", 120 + (index % 3) * 12, 18, "宽带续费"),
            ("娱乐", 96 + (index % 4) * 18, 10, "周末电影"),
            ("教育", 160 + (index % 5) * 25, 16, "专业课程"),
            ("人情", 200 + (index % 6) * 40, 25, "节日礼物"),
            ("宠物", 95 + (index % 3) * 18, 14, "猫粮补货"),
        ]
        if month in (7, 10, 2):
            fixed_expenses.append(("旅行", 1800 + index * 60, 21, "周末短途旅行"))
        if month in (9, 11, 4):
            fixed_expenses.append(("数码", 680 + index * 25, 19, "数码配件"))
        if month in (1, 5):
            fixed_expenses.append(("医疗", 320 + index * 10, 11, "门诊检查"))
        if month in (8, 12):
            fixed_expenses.append(("其他支出", 420 + index * 15, 28, "家庭聚餐"))

        for category_name, amount, day, note in fixed_expenses:
            millis = month_millis(year_month, min(day, days_in_month), 19, 0)
            insert_transaction(
                cur,
                tx_type="EXPENSE",
                amount=amount,
                category_id=category_ids[category_name],
                date_millis=millis,
                note=note,
            )

    conn.commit()

    preview_rows.sort(key=lambda row: row[3], reverse=True)
    return preview_rows


def generate_budgets(conn: sqlite3.Connection, category_ids: dict[str, int]) -> None:
    cur = conn.cursor()
    expense_budget_names = [
        "餐饮",
        "交通",
        "购物",
        "居住",
        "娱乐",
        "医疗",
        "教育",
        "人情",
        "其他支出",
        "宠物",
        "旅行",
        "数码",
        "露营",
    ]
    base_budget = {
        "餐饮": 2600,
        "交通": 700,
        "购物": 1200,
        "居住": 3800,
        "娱乐": 500,
        "医疗": 400,
        "教育": 500,
        "人情": 600,
        "其他支出": 700,
        "宠物": 400,
        "旅行": 1200,
        "数码": 800,
        "露营": 300,
    }

    for index, year_month in enumerate(YEAR_MONTHS):
        created_at = month_millis(year_month, 1, 0, 5)
        total = 0
        for name in expense_budget_names:
            amount = base_budget[name] + (index % 3) * 40
            total += amount
            cur.execute(
                """
                INSERT INTO budgets (yearMonth, categoryId, amountInCent, createdAt, updatedAt)
                VALUES (?, ?, ?, ?, ?)
                """,
                (year_month, category_ids[name], amount_cent(amount), created_at, created_at),
            )
        cur.execute(
            """
            INSERT INTO budgets (yearMonth, categoryId, amountInCent, createdAt, updatedAt)
            VALUES (?, NULL, ?, ?, ?)
            """,
            (year_month, amount_cent(total + 500), created_at, created_at),
        )
    conn.commit()


def generate_feedback(conn: sqlite3.Connection, category_ids: dict[str, int]) -> None:
    cur = conn.cursor()
    feedback_rows = [
        ("早餐豆浆油条", category_ids["餐饮"], 16),
        ("午餐工作餐", category_ids["餐饮"], 20),
        ("地铁通勤", category_ids["交通"], 18),
        ("房租", category_ids["居住"], 12),
        ("周末电影", category_ids["娱乐"], 9),
        ("专业课程", category_ids["教育"], 8),
        ("猫粮补货", category_ids["宠物"], 10),
        ("周末短途旅行", category_ids["旅行"], 6),
        ("数码配件", category_ids["数码"], 5),
        ("设计接单", category_ids["副业"], 10),
        ("差旅报销", category_ids["报销"], 7),
        ("基金分红", category_ids["投资"], 11),
    ]
    last_used = month_millis("2026-05", 11, 18, 0)
    for note, category_id, count in feedback_rows:
        cur.execute(
            """
            INSERT INTO feedback_samples (noteNormalized, predictedCategoryId, selectedCategoryId, count, lastUsed)
            VALUES (?, ?, ?, ?, ?)
            """,
            (note.strip().lower(), category_id, category_id, count, last_used),
        )
    conn.commit()


def export_preview(preview_rows: list[tuple[str, float, str, str, str]]) -> None:
    with PREVIEW_CSV_PATH.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow(["交易类型", "金额", "类别", "日期", "备注"])
        for row in preview_rows[:80]:
            writer.writerow([row[0], f"{row[1]:.2f}", row[2], row[3], row[4]])


def export_summary(conn: sqlite3.Connection) -> None:
    cur = conn.cursor()
    summary = {
        "months": YEAR_MONTHS,
        "transactionCount": cur.execute("SELECT COUNT(*) FROM transactions").fetchone()[0],
        "budgetCount": cur.execute("SELECT COUNT(*) FROM budgets").fetchone()[0],
        "feedbackCount": cur.execute("SELECT COUNT(*) FROM feedback_samples").fetchone()[0],
        "categoryCount": cur.execute("SELECT COUNT(*) FROM categories").fetchone()[0],
        "customCategories": [item.name for item in CUSTOM_CATEGORIES],
        "unusedCategories": ["露营"],
        "migrationCandidates": ["宠物", "旅行", "数码"],
        "categoryPreview": [item.name for item in DEFAULT_CATEGORIES[:8]],
        "notePreview": [row[0] for row in cur.execute("SELECT note FROM transactions ORDER BY dateMillis DESC LIMIT 10").fetchall()],
    }
    with SUMMARY_PATH.open("w", encoding="utf-8") as handle:
        json.dump(summary, handle, ensure_ascii=False, indent=2)


def export_guide() -> None:
    GUIDE_PATH.write_text(
        "\n".join(
            [
                "# Sample Data Import Guide",
                "",
                "Recommended import file: `finance_assistant_sample_backup.zip`",
                "",
                "Import path in app: `我的 -> 恢复备份 -> 选择这个 zip 文件`。",
                "",
                "Data range: `2025-06` to `2026-05`。",
                "Contains transactions, budgets, custom categories and recommendation feedback.",
                "",
                "Category management coverage:",
                "- `露营` is unused and can be deleted directly.",
                "- `宠物` / `旅行` / `数码` have linked records and can be used to test migration or delete-with-records flows.",
                "- All category names are unique and compatible with the new uniqueness rule.",
            ]
        ),
        encoding="utf-8",
    )


def zip_backup() -> None:
    with zipfile.ZipFile(ZIP_PATH, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.write(DB_PATH, arcname=DB_PATH.name)


def main() -> None:
    SAMPLE_DIR.mkdir(parents=True, exist_ok=True)
    for path in (DB_PATH, ZIP_PATH, PREVIEW_CSV_PATH, SUMMARY_PATH):
        if path.exists():
            path.unlink()

    conn = sqlite3.connect(DB_PATH)
    try:
        build_schema(conn)
        category_ids = seed_categories(conn)
        preview_rows = generate_transactions(conn, category_ids)
        generate_budgets(conn, category_ids)
        generate_feedback(conn, category_ids)
        export_preview(preview_rows)
        export_summary(conn)
    finally:
        conn.close()

    export_guide()
    zip_backup()
    print(f"Generated sample backup: {ZIP_PATH}")


if __name__ == "__main__":
    main()
