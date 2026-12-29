package `in`.enterweb.slinger.core.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 1. Create workspaces table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS workspaces (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                clientCode TEXT NOT NULL,
                subnetHint TEXT,
                colorHex INTEGER NOT NULL,
                notes TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                isDefault INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // 2. Seed default workspace
        db.execSQL(
            """
            INSERT OR IGNORE INTO workspaces (id, name, clientCode, subnetHint, colorHex, notes, createdAt, isDefault)
            VALUES ('default_workspace', 'Personal / Default Lab', 'DEFAULT', '192.168.1.0/24', 4278248959, 'Default personal lab environment', 0, 1)
            """.trimIndent()
        )

        // 3. Create offline_assets table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS offline_assets (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                status TEXT NOT NULL,
                version TEXT NOT NULL,
                recordCount INTEGER NOT NULL,
                diskSizeMb REAL NOT NULL,
                checksumSha256 TEXT NOT NULL,
                sourceUrl TEXT NOT NULL,
                lastUpdatedEpochMs INTEGER NOT NULL,
                errorMessage TEXT
            )
            """.trimIndent()
        )

        // 4. Alter host_profiles
        db.execSQL("ALTER TABLE host_profiles ADD COLUMN workspaceId TEXT NOT NULL DEFAULT 'default_workspace'")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_host_profiles_workspaceId ON host_profiles(workspaceId)")

        // 5. Alter runbooks
        db.execSQL("ALTER TABLE runbooks ADD COLUMN workspaceId TEXT NOT NULL DEFAULT 'default_workspace'")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_runbooks_workspaceId ON runbooks(workspaceId)")

        // 6. Alter vault_credentials
        db.execSQL("ALTER TABLE vault_credentials ADD COLUMN workspaceId TEXT NOT NULL DEFAULT 'default_workspace'")
        db.execSQL("ALTER TABLE vault_credentials ADD COLUMN isGlobal INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_vault_credentials_workspaceId ON vault_credentials(workspaceId)")

        // 7. Alter host_watch_targets
        db.execSQL("ALTER TABLE host_watch_targets ADD COLUMN workspaceId TEXT NOT NULL DEFAULT 'default_workspace'")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_host_watch_targets_workspaceId ON host_watch_targets(workspaceId)")

        // 8. Alter speed_test_results
        db.execSQL("ALTER TABLE speed_test_results ADD COLUMN workspaceId TEXT NOT NULL DEFAULT 'default_workspace'")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_speed_test_results_workspaceId ON speed_test_results(workspaceId)")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS vpn_profiles (
                id TEXT NOT NULL PRIMARY KEY,
                workspaceId TEXT NOT NULL DEFAULT 'default_workspace',
                profileName TEXT NOT NULL,
                protocol TEXT NOT NULL,
                remoteHost TEXT NOT NULL,
                remotePort INTEGER NOT NULL,
                configJson TEXT NOT NULL,
                secretVaultAlias TEXT,
                splitTunnelMode TEXT NOT NULL DEFAULT 'BYPASS',
                splitTunnelPackagesJson TEXT NOT NULL DEFAULT '[]',
                customDns TEXT NOT NULL DEFAULT '1.1.1.1, 8.8.8.8',
                customMtu INTEGER NOT NULL DEFAULT 1420,
                lanBypass INTEGER NOT NULL DEFAULT 1,
                autoReconnect INTEGER NOT NULL DEFAULT 1,
                createdAtEpochMs INTEGER NOT NULL,
                lastUsedEpochMs INTEGER
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_vpn_profiles_workspaceId ON vpn_profiles(workspaceId)")
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_chat_threads (
                id TEXT NOT NULL PRIMARY KEY,
                workspaceId TEXT NOT NULL DEFAULT 'default_workspace',
                title TEXT NOT NULL,
                providerType TEXT NOT NULL DEFAULT 'GEMINI',
                modelId TEXT NOT NULL DEFAULT 'gemini-3.8-flash',
                pinnedIncidentCaseId TEXT,
                createdAtEpochMs INTEGER NOT NULL,
                updatedAtEpochMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_threads_workspaceId ON ai_chat_threads(workspaceId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_threads_updatedAtEpochMs ON ai_chat_threads(updatedAtEpochMs)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_chat_messages (
                id TEXT NOT NULL PRIMARY KEY,
                threadId TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                reasoningContent TEXT,
                toolCallsJson TEXT,
                toolOutputsJson TEXT,
                imageAttachmentUri TEXT,
                isRedacted INTEGER NOT NULL DEFAULT 1,
                timestampEpochMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_messages_threadId ON ai_chat_messages(threadId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_messages_timestampEpochMs ON ai_chat_messages(timestampEpochMs)")
    }
}

