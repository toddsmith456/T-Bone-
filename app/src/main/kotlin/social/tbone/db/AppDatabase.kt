package social.tbone.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        EventEntity::class,
        ProfileEntity::class,
        NotificationEntity::class,
        NoteEntity::class,
        CalendarEventEntity::class,
        NoteFolderEntity::class,
        NoteAttachmentEntity::class,
        GeohashMessageEntity::class,
        BookmarkFolderEntity::class,
        BookmarkEntity::class,
        DecoyNoteEntity::class,
        DecoyNoteFolderEntity::class,
        DecoyNoteAttachmentEntity::class,
        MediaScanCacheEntity::class,
        EngagementCacheEntity::class,
        VerifiedTokenEntity::class,
        TokenLedgerStateEntity::class,
        ProfileOverrideEntity::class,
    ],
    version = 23,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun geohashMessageDao(): GeohashMessageDao
    abstract fun profileDao(): ProfileDao
    abstract fun notificationDao(): NotificationDao
    abstract fun noteDao(): NoteDao
    abstract fun calendarEventDao(): CalendarEventDao
    abstract fun noteFolderDao(): NoteFolderDao
    abstract fun noteAttachmentDao(): NoteAttachmentDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun decoyNoteDao(): DecoyNoteDao
    abstract fun decoyNoteFolderDao(): DecoyNoteFolderDao
    abstract fun decoyNoteAttachmentDao(): DecoyNoteAttachmentDao
    abstract fun mediaScanCacheDao(): MediaScanCacheDao
    abstract fun engagementCacheDao(): EngagementCacheDao
    abstract fun tokenCacheDao(): TokenCacheDao
    abstract fun profileOverrideDao(): ProfileOverrideDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profiles` " +
                        "(`pubkey` TEXT NOT NULL, `contentJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`pubkey`))"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE events ADD COLUMN accountPubkey TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_events_kind_accountPubkey ON events (kind, accountPubkey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_events_createdAt ON events (createdAt)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notifications` (" +
                        "`id` TEXT NOT NULL, `pubkey` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                        "`json` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_notifications_pubkey_createdAt " +
                        "ON notifications (pubkey, createdAt)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notes` (" +
                        "`id` TEXT NOT NULL, `ciphertext` BLOB NOT NULL, `iv` BLOB NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Checklists share the same encrypted storage; existing rows are notes.
                db.execSQL("ALTER TABLE notes ADD COLUMN kind TEXT NOT NULL DEFAULT 'note'")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Pin + manual ordering for the notes list.
                db.execSQL("ALTER TABLE notes ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN sortOrder REAL NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Repeating events — recurrence columns (defaults keep old rows).
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN repeatUnit TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN repeatInterval INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Notes: folders, titles, and inline attachments.
                db.execSQL("ALTER TABLE notes ADD COLUMN folderId TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN titleCiphertext BLOB")
                db.execSQL("ALTER TABLE notes ADD COLUMN titleIv BLOB")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `note_folders` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`pinned` INTEGER NOT NULL DEFAULT 0, `sortOrder` REAL NOT NULL DEFAULT 0, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `note_attachments` (" +
                        "`id` TEXT NOT NULL, `noteId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`mime` TEXT NOT NULL, `ciphertext` BLOB NOT NULL, `iv` BLOB NOT NULL, " +
                        "`size` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_note_attachments_noteId " +
                        "ON note_attachments (noteId)"
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Repeating events can end on a chosen date (null = never ends).
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN repeatEndMillis INTEGER")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `geohash_messages` (" +
                        "`id` TEXT NOT NULL, `channel_code` TEXT NOT NULL, `pubkey` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, `content` TEXT NOT NULL, " +
                        "`nickname` TEXT, `own` INTEGER NOT NULL DEFAULT 0, `cached_at` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_geohash_messages_channel_created ON geohash_messages (channel_code, created_at)")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Folder pins are independent from global Notes-list pins.
                db.execSQL("ALTER TABLE notes ADD COLUMN folderPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Locally stored bookmarks. Folder names and event payloads are encrypted by the repository.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmark_folders` (" +
                        "`id` TEXT NOT NULL, `encryptedName` BLOB NOT NULL, `iv` BLOB NOT NULL, " +
                        "`sortOrder` REAL NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` TEXT NOT NULL, `folderId` TEXT NOT NULL, `ciphertext` BLOB NOT NULL, " +
                        "`iv` BLOB NOT NULL, `sortOrder` REAL NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`), FOREIGN KEY(`folderId`) REFERENCES `bookmark_folders`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bookmarks_folderId_sortOrder` " +
                        "ON `bookmarks` (`folderId`, `sortOrder`)"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Calendar events — encrypted title/description.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `calendar_events` (" +
                        "`id` TEXT NOT NULL, `titleCiphertext` BLOB NOT NULL, `titleIv` BLOB NOT NULL, " +
                        "`descriptionCiphertext` BLOB, `descriptionIv` BLOB, " +
                        "`startMillis` INTEGER NOT NULL, `endMillis` INTEGER NOT NULL, " +
                        "`allDay` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_calendar_events_startMillis " +
                        "ON calendar_events (startMillis)"
                )
            }
        }

        /**
         * Online bookmarks: folders gained a kind (OFFLINE / ONLINE / MISC) and,
         * for online ones, the NIP-51 `d` identifier they are published under.
         * Existing folders are all local, so the defaults make this a no-op for
         * them.
         */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE bookmark_folders ADD COLUMN kind TEXT NOT NULL DEFAULT 'OFFLINE'"
                )
                // Room compares the migrated schema against the entity declaration
                // and throws IllegalStateException ("Migration didn't properly
                // handle") if they disagree — which crashes the app on first open,
                // before any UI exists. Two rules matter here:
                //  - keep the DEFAULT clause only where the entity declares one
                //    (`kind`), and add `dTag` with no default because the entity
                //    has none;
                //  - do NOT create an index the entity does not declare. The `d`
                //    tag lookup that wanted one goes through a plain scan of a
                //    table holding a handful of folders.
                db.execSQL("ALTER TABLE bookmark_folders ADD COLUMN dTag TEXT")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `geohash_messages_new` (`id` TEXT NOT NULL, `channel_code` TEXT NOT NULL, `pubkey` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `content` TEXT NOT NULL, `nickname` TEXT, `own` INTEGER NOT NULL, `cached_at` INTEGER NOT NULL, PRIMARY KEY(`id`, `channel_code`))")
                db.execSQL("INSERT OR IGNORE INTO geohash_messages_new SELECT id, channel_code, pubkey, created_at, content, nickname, own, cached_at FROM geohash_messages")
                db.execSQL("DROP TABLE geohash_messages")
                db.execSQL("ALTER TABLE geohash_messages_new RENAME TO geohash_messages")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_geohash_messages_channel_code_cached_at` ON `geohash_messages` (`channel_code`, `cached_at`)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Decoy Notepad front — fully isolated storage so the decoy
                // never leaks real notes and vice-versa.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `decoy_notes` (" +
                        "`id` TEXT NOT NULL, `ciphertext` BLOB NOT NULL, `iv` BLOB NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL DEFAULT 'note', `pinned` INTEGER NOT NULL DEFAULT 0, " +
                        "`folderPinned` INTEGER NOT NULL DEFAULT 0, `sortOrder` REAL NOT NULL DEFAULT 0, " +
                        "`folderId` TEXT, `titleCiphertext` BLOB, `titleIv` BLOB, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `decoy_note_folders` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`pinned` INTEGER NOT NULL DEFAULT 0, `sortOrder` REAL NOT NULL DEFAULT 0, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `decoy_note_attachments` (" +
                        "`id` TEXT NOT NULL, `noteId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`mime` TEXT NOT NULL, `ciphertext` BLOB NOT NULL, `iv` BLOB NOT NULL, " +
                        "`size` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_decoy_note_attachments_noteId " +
                        "ON decoy_note_attachments (noteId)"
                )
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Offline AI NSFW scan cache keyed by Keystore HMAC-SHA256.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_scan_cache` (" +
                        "`keyHmac` TEXT NOT NULL, " +
                        "`explicitScore` REAL NOT NULL, " +
                        "`suggestiveScore` REAL NOT NULL, " +
                        "`stageReached` INTEGER NOT NULL, " +
                        "`modelVersion` INTEGER NOT NULL, " +
                        "`scannedAt` INTEGER NOT NULL, " +
                        "`userOverrideAllow` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`keyHmac`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_scan_cache_scannedAt` " +
                        "ON `media_scan_cache` (`scannedAt`)"
                )
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Profile caching upgrades: usage-based eviction, follow pinning, SWR freshness,
                // and normalized offline search text.
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `lastAccessedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `fetchedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `isFollowed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `searchText` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_profiles_isFollowed_lastAccessedAt` " +
                        "ON `profiles` (`isFollowed`, `lastAccessedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_profiles_createdAt` " +
                        "ON `profiles` (`createdAt`)"
                )
                // Cold-start engagement counts cache (per account + event).
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `engagement_cache` (" +
                        "`eventId` TEXT NOT NULL, " +
                        "`accountPubkey` TEXT NOT NULL, " +
                        "`likeCount` INTEGER NOT NULL, " +
                        "`replyCount` INTEGER NOT NULL, " +
                        "`likedByMe` INTEGER NOT NULL DEFAULT 0, " +
                        "`repliedByMe` INTEGER NOT NULL DEFAULT 0, " +
                        "`myReactionContent` TEXT, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`eventId`, `accountPubkey`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_engagement_cache_updatedAt` " +
                        "ON `engagement_cache` (`updatedAt`)"
                )
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `verified_tokens` (" +
                        "`offerId` TEXT NOT NULL, " +
                        "`claimId` TEXT NOT NULL, " +
                        "`slug` TEXT NOT NULL, " +
                        "`recipientPubkey` TEXT NOT NULL, " +
                        "`senderPubkey` TEXT NOT NULL, " +
                        "`offeredAt` INTEGER NOT NULL, " +
                        "`claimedAt` INTEGER NOT NULL, " +
                        "`relayHint` TEXT, " +
                        "`verifiedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`offerId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_verified_tokens_slug_recipientPubkey_claimedAt` " +
                        "ON `verified_tokens` (`slug`, `recipientPubkey`, `claimedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_verified_tokens_slug_senderPubkey_offeredAt` " +
                        "ON `verified_tokens` (`slug`, `senderPubkey`, `offeredAt`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `token_ledgers` (" +
                        "`pubkey` TEXT NOT NULL, " +
                        "`slug` TEXT NOT NULL, " +
                        "`ledgerEventId` TEXT NOT NULL, " +
                        "`ledgerCreatedAt` INTEGER NOT NULL, " +
                        "`verifiedCount` INTEGER NOT NULL, " +
                        "`latestClaimedAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`pubkey`, `slug`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_token_ledgers_slug_verifiedCount_latestClaimedAt` " +
                        "ON `token_ledgers` (`slug`, `verifiedCount`, `latestClaimedAt`)"
                )
            }
        }

        /**
         * 21 -> 22 adds the events index used by `getRecentByAuthor`.
         *
         * Room compares the migrated schema against the schema generated from the
         * @Entity and rejects the database if an index is missing, so this must
         * match `EventEntity` exactly. No table is rebuilt and no row is touched.
         */
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_events_pubkey_createdAt` " +
                        "ON `events` (`pubkey`, `createdAt`)"
                )
            }
        }

        /** 22 -> 23 adds private, owner/target-keyed display overrides only. */
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profile_overrides` (" +
                        "`ownerPubkey` TEXT NOT NULL, `targetPubkey` TEXT NOT NULL, " +
                        "`nickname` TEXT, `picturePath` TEXT, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`ownerPubkey`, `targetPubkey`))"
                )
            }
        }
    }
}
