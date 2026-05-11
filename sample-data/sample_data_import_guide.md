# Sample Data Import Guide

Recommended import file: `finance_assistant_sample_backup.zip`

Import path in app: `我的 -> 恢复备份 -> 选择这个 zip 文件`。

Data range: `2025-06` to `2026-05`。
Contains transactions, budgets, custom categories and recommendation feedback.

Category management coverage:
- `露营` is unused and can be deleted directly.
- `宠物` / `旅行` / `数码` have linked records and can be used to test migration or delete-with-records flows.
- All category names are unique and compatible with the new uniqueness rule.