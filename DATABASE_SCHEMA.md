# DocuSuite 2.0 — Database Schema

> **Verified Against:** [`data/src/main/kotlin/com/docusuite/data/database/DocumentUtilityDatabase.kt`](data/src/main/kotlin/com/docusuite/data/database/DocumentUtilityDatabase.kt), [`data/build.gradle.kts`](data/build.gradle.kts), and [`data/src/main/kotlin/com/docusuite/data/preferences/DataStoreSettingsRepository.kt`](data/src/main/kotlin/com/docusuite/data/preferences/DataStoreSettingsRepository.kt).

---

## 1. Room Database (`DocumentUtilityDatabase`, Version `1`)

- **Schema Export Configuration:** `exportSchema = true` and `room { schemaDirectory("$projectDir/schemas") }` (`data/build.gradle.kts:27-29`).
- **Confirmed Gap (`GAP-001`):** `data/schemas/` **does not exist in the repository yet** — no exported `1.json` snapshot is committed for migration verification tests.

### 1.1 `files` (`FileEntity`)
| Column | SQL Type / Kotlin | Constraints / Notes |
|---|---|---|
| `id` | `INTEGER` (`Long`) | `PRIMARY KEY AUTOINCREMENT` |
| `display_name` | `TEXT` (`String`) | User-visible filename |
| `mime_type` | `TEXT` (`String`) | MIME type string |
| `extension` | `TEXT` (`String`) | Extension without leading dot |
| `file_size` | `INTEGER` (`Long`) | Bytes |
| `source_uri` | `TEXT` (`String`) | SAF `content://` or app `file://` URI (`BUG-002` to migrate to `FileProvider`) |
| `created_at` | `INTEGER` (`Long`) | Epoch ms |
| `modified_at` | `INTEGER` (`Long`) | Epoch ms |
| `category` | `TEXT` (`String`) | Logical category (`PDF`, `IMAGE`, `SCAN`, etc.) |
| `is_starred` | `INTEGER` (`Boolean`) | Default `false` |

DAOs: `observeAll()`, `observeStarred()`, `observeRecent(limit)`, `upsert()`, `setStarred(id, starred)`, `rename(id, newName, modifiedAt)`, `deleteById(id)`, `clearAll()`.

### 1.2 `conversion_history` (`ConversionHistoryEntity`)
| Column | SQL Type / Kotlin | Constraints / Notes |
|---|---|---|
| `id` | `INTEGER` (`Long`) | `PRIMARY KEY AUTOINCREMENT` |
| `source_file_name` | `TEXT` (`String`) | Original name |
| `source_format` | `TEXT` (`String`) | Format code |
| `target_format` | `TEXT` (`String`) | Format code |
| `output_uri` | `TEXT?` (`String?`) | Nullable on failure |
| `output_file_name` | `TEXT?` (`String?`) | Nullable on failure |
| `output_size_bytes` | `INTEGER` (`Long`) | Output size in bytes |
| `conversion_status` | `TEXT` (`String`) | Status enum string |
| `conversion_duration` | `INTEGER` (`Long`) | Duration in ms |
| `created_at` | `INTEGER` (`Long`) | Epoch ms |
| `error_code` | `TEXT?` (`String?`) | Mapped `ErrorCode` |
| `error_message` | `TEXT?` (`String?`) | User-readable error text |

DAOs: `observeAll()`, `observeRecent(limit)`, `insert()`, `deleteById(id)`, `clearAll()`.

### 1.3 `scan_documents` (`ScanDocumentEntity`)
| Column | SQL Type / Kotlin | Constraints / Notes |
|---|---|---|
| `id` | `INTEGER` (`Long`) | `PRIMARY KEY AUTOINCREMENT` |
| `document_name` | `TEXT` (`String`) | Scan bundle title |
| `page_count` | `INTEGER` (`Int`) | Pages in document |
| `created_at` | `INTEGER` (`Long`) | Epoch ms |
| `modified_at` | `INTEGER` (`Long`) | Epoch ms |
| `export_uri` | `TEXT?` (`String?`) | Exported PDF/image URI |
| `ocr_language` | `TEXT?` (`String?`) | e.g., `en`, `hi` |
| `extracted_text_preview` | `TEXT?` (`String?`) | Short preview snippet |

DAOs: `observeAll()`, `upsert()`, `deleteById(id)`, `clearAll()`.

---

## 2. DataStore Preferences (`DataStoreSettingsRepository`)

| Preference Key | Type | Wired to Runtime Behavior? |
|---|---|---|
| `theme_mode` | `String` | **Yes** (`MainActivity.kt:76-79`) |
| `onboarding_completed` | `Boolean` | **Yes** (`MainActivity.kt:81-87`) |
| `app_language` | `String` | **No** (`BUG-008` — needs `AppCompatDelegate.setApplicationLocales` + `values-hi`) |
| `default_image_quality` | `Int` | **No** (`BUG-008` — tool screens hardcode defaults) |
| `default_pdf_compression` | `String` | **No** (`BUG-008`) |
| `preferred_output_format` | `String` | **No** (`BUG-008`) |
| `save_preference` | `String` | Partial |
| `strip_metadata_default` | `Boolean` | **No** (`BUG-008`, plus `stripMetadata = false` is a no-op — `BUG-007`) |

---

## 3. Proposed Room v2 Migration (For Stage 3 — Phase 1/3)

Never use `fallbackToDestructiveMigration()` in production. Add an explicit `Migration(1, 2)` and commit exported `1.json` / `2.json` schema files under `data/schemas/`.

```sql
CREATE TABLE IF NOT EXISTS `document_versions` (
    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    `file_id` INTEGER NOT NULL,
    `version_number` INTEGER NOT NULL,
    `uri` TEXT NOT NULL,
    `file_size` INTEGER NOT NULL,
    `change_summary` TEXT,
    `created_at` INTEGER NOT NULL,
    FOREIGN KEY(`file_id`) REFERENCES `files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS `index_document_versions_file_id` ON `document_versions` (`file_id`);
```

Also consider adding an `is_uri_accessible` check on read (without deleting user history rows silently) so revoked SAF permissions display gracefully.
