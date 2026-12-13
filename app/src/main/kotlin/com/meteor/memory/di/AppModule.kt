package com.meteor.memory.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.meteor.memory.BuildConfig
import com.meteor.memory.backup.SettingsSnapshotBackupModule
import com.meteor.memory.backup.SettingsSnapshotStore
import com.meteor.memory.core.backup.BackupModule
import com.meteor.memory.core.backup.BackupRetentionProvider
import com.meteor.memory.core.backup.ExternalBackupMirror
import com.meteor.memory.core.backup.NoExternalBackupMirror
import com.meteor.memory.core.backup.PlaintextBackupModule
import com.meteor.memory.core.crypto.AesGcmFileCrypto
import com.meteor.memory.core.crypto.AppLock
import com.meteor.memory.core.crypto.EncryptedPrefsAppLock
import com.meteor.memory.core.crypto.FileCrypto
import com.meteor.memory.core.crypto.MediaKeyStore
import com.meteor.memory.core.crypto.SecretStore
import com.meteor.memory.core.crypto.androidKeystoreFileCrypto
import com.meteor.memory.core.crypto.androidKeystoreSecretStore
import com.meteor.memory.core.log.AppLog
import com.meteor.memory.core.log.FileAppLogger
import com.meteor.memory.core.log.LogExporter
import com.meteor.memory.core.storage.AlbumRepository
import com.meteor.memory.core.storage.AiChatStore
import com.meteor.memory.core.storage.ArchiveRecordDeleter
import com.meteor.memory.core.storage.AttachmentStore
import com.meteor.memory.core.storage.DiaryQueries
import com.meteor.memory.core.storage.EncryptedAiChatStore
import com.meteor.memory.core.storage.EncryptedAttachmentStore
import com.meteor.memory.core.storage.EncryptedImageStore
import com.meteor.memory.core.storage.EncryptedMediaStore
import com.meteor.memory.core.storage.EncryptedQuestionStore
import com.meteor.memory.core.storage.ImageStore
import com.meteor.memory.core.storage.MediaStore
import com.meteor.memory.core.storage.MoodQueries
import com.meteor.memory.core.storage.PersonQueries
import com.meteor.memory.core.storage.PrivateArchiveRecordDeleter
import com.meteor.memory.core.storage.PrivateDiaryQueries
import com.meteor.memory.core.storage.PrivateMoodQueries
import com.meteor.memory.core.storage.PrivatePersonQueries
import com.meteor.memory.core.storage.PrivateRecordScanner
import com.meteor.memory.core.storage.PrivateRecordStampScanner
import com.meteor.memory.core.storage.PrivateStorageRouter
import com.meteor.memory.core.storage.QuestionStore
import com.meteor.memory.core.storage.RecordReader
import com.meteor.memory.core.storage.RecordScanner
import com.meteor.memory.core.storage.RecordStampScanner
import com.meteor.memory.core.storage.StorageLayout
import com.meteor.memory.core.storage.StorageRouter
import com.meteor.memory.core.time.SystemTimeModule
import com.meteor.memory.core.time.TimeModule
import com.meteor.memory.feature.ai.AiModule
import com.meteor.memory.feature.ai.FilePersonaStore
import com.meteor.memory.feature.ai.MeteorAiModule
import com.meteor.memory.feature.editor.EditorModule
import com.meteor.memory.feature.editor.MarkdownEditorModule
import com.meteor.memory.feature.settings.AppSettings
import com.meteor.memory.feature.settings.SettingsRepository
import com.meteor.memory.system.NotificationFeature
import com.meteor.memory.ui.ai.AiGate
import com.meteor.memory.ui.ai.AiSettingsReader
import com.meteor.memory.ui.attachments.AttachmentRecordScanner
import com.meteor.memory.update.UpdateService
import com.meteor.memory.ui.life.BirthdayProfileStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Distinguishes the media data key (ADR-063) from the archive's Keystore key.
 * Both are [FileCrypto]s, so an unqualified second binding would be ambiguous.
 */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class MediaKeyCrypto

/**
 * Composition root. `:app` is the only module that knows about Hilt, which keeps
 * every `:core-*` / `:feature-*` module free of the DI framework.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTimeModule(): TimeModule = SystemTimeModule()

    @Provides
    @Singleton
    fun provideFileCrypto(): FileCrypto = androidKeystoreFileCrypto()

    /**
     * Random 256-bit media data key (ADR-063), generated on first use and kept in
     * process memory. The file only ever holds the Keystore-wrapped copy.
     */
    @Provides
    @Singleton
    fun provideMediaKeyStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
    ): MediaKeyStore = MediaKeyStore(
        file = File(context.filesDir, MEDIA_KEY_FILE_NAME),
        wrappingCrypto = fileCrypto,
    )

    /**
     * File crypto over the in-process media data key: media chunks are encrypted
     * here (so they can run in parallel) instead of inside the keystore daemon.
     */
    @Provides
    @Singleton
    @MediaKeyCrypto
    fun provideMediaKeyCrypto(mediaKeyStore: MediaKeyStore): FileCrypto =
        AesGcmFileCrypto { mediaKeyStore.key() }

    @Provides
    @Singleton
    fun provideAppLock(
        @ApplicationContext context: Context,
    ): AppLock = EncryptedPrefsAppLock(context)

    @Provides
    @Singleton
    fun provideStorageRouter(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
        timeModule: TimeModule,
        @MediaKeyCrypto mediaKeyCrypto: FileCrypto,
    ): StorageRouter = PrivateStorageRouter(context, fileCrypto, timeModule, mediaKeyCrypto)

    @Provides
    @Singleton
    fun provideDiaryQueries(
        @ApplicationContext context: Context,
        storageRouter: StorageRouter,
    ): DiaryQueries = PrivateDiaryQueries(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        router = storageRouter,
    )

    @Provides
    @Singleton
    fun provideMoodQueries(        @ApplicationContext context: Context,
        storageRouter: StorageRouter,
    ): MoodQueries = PrivateMoodQueries(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        router = storageRouter,
    )

    @Provides
    @Singleton
    fun provideArchiveRecordDeleter(
        storageRouter: StorageRouter,
    ): ArchiveRecordDeleter = PrivateArchiveRecordDeleter(storageRouter)

    @Provides
    @Singleton
    fun providePersonQueries(
        @ApplicationContext context: Context,
        storageRouter: StorageRouter,
    ): PersonQueries = PrivatePersonQueries(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        router = storageRouter,
    )

    /** Legacy images now use the unified payload format (ADR-067). */
    @Provides
    @Singleton
    fun provideImageStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
        @MediaKeyCrypto mediaKeyCrypto: FileCrypto,
    ): ImageStore = EncryptedImageStore(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        crypto = fileCrypto,
        mediaKeyCrypto = mediaKeyCrypto,
    )

    @Provides
    @Singleton
    fun provideEditorModule(
        storageRouter: StorageRouter,
        imageStore: ImageStore,
    ): EditorModule = MarkdownEditorModule(storageRouter, imageStore)

    /** AI credentials share the archive's Keystore AES-256-GCM key (ADR-027). */
    @Provides
    @Singleton
    fun provideSecretStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
    ): SecretStore = androidKeystoreSecretStore(context, fileCrypto)

    @Provides
    @Singleton
    fun provideBirthdayProfileStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
    ): BirthdayProfileStore {
        val layout = StorageLayout(File(context.filesDir, StorageLayout.ROOT_NAME))
        return BirthdayProfileStore(
            file = layout.birthProfileFile(),
            crypto = fileCrypto,
            // Pre-v1.3.0 ciphertext location; migrated on first use (ADR-040).
            legacyFile = File(context.filesDir, LEGACY_BIRTH_PROFILE_NAME),
        )
    }

    /** Chat history is encrypted with the same key and never scanned as records. */
    @Provides
    @Singleton
    fun provideAiChatStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
    ): AiChatStore = EncryptedAiChatStore(File(context.filesDir, StorageLayout.ROOT_NAME), fileCrypto)

    /**
     * 每日一问 (ADR-068). Encrypted JSON per question with the archive's Keystore
     * key, not the media payload key: a question is small text, and the split
     * follows ADR-067's text/binary boundary.
     */
    @Provides
    @Singleton
    fun provideQuestionStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
    ): QuestionStore = EncryptedQuestionStore(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        crypto = fileCrypto,
    )

    @Provides
    @Singleton
    fun provideAiSettingsReader(
        settingsRepository: SettingsRepository,
        secretStore: SecretStore,
    ): AiSettingsReader = AiSettingsReader(settingsRepository, secretStore)

    @Provides
    @Singleton
    fun provideAiGate(reader: AiSettingsReader): AiGate = AiGate(reader)

    /**
     * The AI domain (ADR-027): skills, a bounded permissioned agent and the user's
     * own provider credentials. Records are read through [RecordScanner], the
     * persona snapshot is written through the frozen [StorageRouter], and the
     * skill assets are loaded from this APK.
     */
    @Provides
    @Singleton
    fun provideAiModule(
        @ApplicationContext context: Context,
        recordScanner: RecordScanner,
        attachmentStore: AttachmentStore,
        personQueries: PersonQueries,
        moodQueries: MoodQueries,
        diaryQueries: DiaryQueries,
        questionStore: QuestionStore,
        archiveRecordDeleter: ArchiveRecordDeleter,
        storageRouter: StorageRouter,
    ): AiModule = MeteorAiModule(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        scanner = AttachmentRecordScanner(
            records = recordScanner,
            attachments = attachmentStore,
            rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        ),
        personQueries = personQueries,
        moodQueries = moodQueries,
        diaryQueries = diaryQueries,
        questionStore = questionStore,
        archiveRecordDeleter = archiveRecordDeleter,
        // Read-only attachment tools reuse the same store the importer writes to.
        attachments = attachmentStore,
        personaStore = FilePersonaStore(storageRouter),
        skillLoader = { path ->
            runCatching {
                context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
        },
    )

    /**
     * `:core-backup` may not depend on `:feature-settings` (that edge runs the
     * other way), so the retention count is injected as a cached provider here.
     */
    @Provides
    @Singleton
    fun provideBackupRetentionProvider(
        settingsRepository: SettingsRepository,
    ): BackupRetentionProvider {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val cached = settingsRepository.settings
            .map { it.backupRetention }
            .stateIn(
                scope = scope,
                started = SharingStarted.Eagerly,
                initialValue = AppSettings.DEFAULT_BACKUP_RETENTION,
            )
        return BackupRetentionProvider { cached.value }
    }

    /**
     * Encrypted settings snapshot inside the archive root (ADR-040). It is
     * written by the backup decorator, not by the settings screen.
     */
    @Provides
    @Singleton
    fun provideSettingsSnapshotStore(
        @ApplicationContext context: Context,
        fileCrypto: FileCrypto,
        settingsRepository: SettingsRepository,
        appLog: AppLog,
    ): SettingsSnapshotStore {
        val layout = StorageLayout(File(context.filesDir, StorageLayout.ROOT_NAME))
        return SettingsSnapshotStore(
            file = layout.settingsSnapshotFile(),
            crypto = fileCrypto,
            settingsRepository = settingsRepository,
            appLog = appLog,
        )
    }

    /**
     * The frozen [BackupModule] interface is untouched; this wires the app-level
     * decorator that adds the birth profile and the settings snapshot (ADR-040).
     */
    @Provides
    @Singleton
    fun provideBackupModule(
        @ApplicationContext context: Context,
        storageRouter: StorageRouter,
        retentionProvider: BackupRetentionProvider,
        mirror: ExternalBackupMirror,
        settingsSnapshotStore: SettingsSnapshotStore,
        birthdayProfileStore: BirthdayProfileStore,
        mediaStore: MediaStore,
        appLog: AppLog,
    ): BackupModule = SettingsSnapshotBackupModule(
        delegate = PlaintextBackupModule(
            context = context,
            router = storageRouter,
            retentionProvider = retentionProvider,
            mirror = mirror,
            mediaStore = mediaStore,
        ),
        settingsSnapshotStore = settingsSnapshotStore,
        birthdayProfileStore = birthdayProfileStore,
        appLog = appLog,
    )

    @Provides
    @Singleton
    fun provideExternalBackupMirror(): ExternalBackupMirror = NoExternalBackupMirror

    @Provides
    @Singleton
    fun provideAppLog(@ApplicationContext context: Context): AppLog = FileAppLogger(context)

    @Provides
    @Singleton
    fun provideLogExporter(
        @ApplicationContext context: Context,
        appLog: AppLog,
    ): LogExporter = LogExporter(context, appLog)

    @Provides
    @Singleton
    fun provideRecordScanner(
        @ApplicationContext context: Context,
        storageRouter: StorageRouter,
    ): RecordScanner = PrivateRecordScanner(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        router = storageRouter,
    )

    /**
     * Single-file decryption for the incremental index rebuild.
     *
     * The same [PrivateRecordScanner] instance implements both interfaces, so
     * this binding and [provideRecordScanner] must not be merged: Hilt binds by
     * declared return type, and `:core-index` asks for this one specifically.
     */
    @Provides
    @Singleton
    fun provideRecordReader(
        @ApplicationContext context: Context,
        storageRouter: StorageRouter,
    ): RecordReader = PrivateRecordScanner(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        router = storageRouter,
    )

    /** Filesystem-only view of the archive, used to skip unchanged records. */
    @Provides
    @Singleton
    fun provideRecordStampScanner(
        @ApplicationContext context: Context,
    ): RecordStampScanner = PrivateRecordStampScanner(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
    )

    /** Attachments now use the unified payload format too (ADR-067). */
    @Provides
    @Singleton
    fun provideAttachmentStore(
        @ApplicationContext context: Context,
        crypto: FileCrypto,
        @MediaKeyCrypto mediaKeyCrypto: FileCrypto,
    ): AttachmentStore = EncryptedAttachmentStore(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        crypto = crypto,
        mediaKeyCrypto = mediaKeyCrypto,
    )

    /** Unified media storage for images, video and audio (ADR-052, ADR-063). */
    @Provides
    @Singleton
    fun provideMediaStore(
        @ApplicationContext context: Context,
        crypto: FileCrypto,
        @MediaKeyCrypto mediaKeyCrypto: FileCrypto,
    ): MediaStore = EncryptedMediaStore(
        rootDir = File(context.filesDir, StorageLayout.ROOT_NAME),
        crypto = crypto,
        mediaKeyCrypto = mediaKeyCrypto,
    )

    /** Album view over the media store, legacy images and imported files (ADR-052, ADR-065). */
    @Provides
    @Singleton
    fun provideAlbumRepository(
        mediaStore: MediaStore,
        imageStore: ImageStore,
        attachmentStore: AttachmentStore,
    ): AlbumRepository = AlbumRepository(mediaStore, imageStore, attachmentStore)

    @Provides
    @Singleton
    fun provideSettingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("meteor_settings") },
        )

    @Provides
    @Singleton
    fun provideSettingsRepository(
        store: DataStore<Preferences>,
    ): SettingsRepository = SettingsRepository(store)

    @Provides
    @Singleton
    fun provideUpdateService(
        @ApplicationContext context: Context,
        notificationFeature: NotificationFeature,
        appLog: AppLog,
    ): UpdateService = UpdateService(context, BuildConfig.VERSION_NAME, notificationFeature, appLog)

    /** Pre-v1.3.0 birth profile ciphertext location directly under `filesDir`. */
    private const val LEGACY_BIRTH_PROFILE_NAME = "meteor_birth_profile"

    /** Wrapped media data key under `filesDir` (ADR-063); never backed up. */
    private const val MEDIA_KEY_FILE_NAME = "media_key.bin"
}
