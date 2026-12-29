package com.justnpcx.starveil.feature.ssh.di

import android.content.Context
import android.os.Build
import com.justnpcx.starveil.feature.ssh.crypto.AndroidKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.KeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.KeystoreSecretCipher
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.crypto.SshKeystoreSecretStore
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.pairing.SshPairingService
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.sync.SshSyncKeyManager
import com.justnpcx.starveil.feature.ssh.sync.SshSyncService
import com.justnpcx.starveil.feature.ssh.sync.SocketWebdavTransport
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncService
import com.justnpcx.starveil.feature.ssh.sync.WebdavTransport
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.feature.ssh.session.AndroidSshSessionPlatform
import com.justnpcx.starveil.feature.ssh.session.SshConnectionManager
import com.justnpcx.starveil.feature.ssh.session.SshSessionPlatform
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * SSH database and crypto bindings. Every provider is lazy: when the feature
 * flag is off nothing injects them, so `starveil-ssh.db` is never created.
 */
@Module
@InstallIn(SingletonComponent::class)
object SshModule {

    @Provides
    @Singleton
    fun providePassphraseStore(@ApplicationContext context: Context): SshKeystoreSecretStore =
        SshKeystoreSecretStore(context)

    @Provides
    @Singleton
    fun provideSecretCipher(): SecretCipher = KeystoreSecretCipher()

    @Provides
    @Singleton
    fun provideKeystoreAesGcm(): KeystoreAesGcm = AndroidKeystoreAesGcm()

    @Provides
    @Singleton
    fun provideKeyMaterialCipher(keystore: KeystoreAesGcm): KeyMaterialCipher =
        EnvelopeKeyMaterialCipher(keystore)

    @Provides
    @Singleton
    fun provideSshDatabase(
        @ApplicationContext context: Context,
        passphraseStore: SshKeystoreSecretStore,
    ): SshDatabase = SshDatabase.build(
        context = context,
        passphrase = passphraseStore.getOrCreatePassphrase(),
        deviceName = Build.MODEL ?: "Android",
    )

    @Provides
    @Singleton
    fun provideSshStore(
        database: SshDatabase,
        cipher: SecretCipher,
        keyCipher: KeyMaterialCipher,
    ): SshStore = SshStore(database, cipher, keyCipher = keyCipher)

    @Provides
    @Singleton
    fun provideTerminalPrefsStore(@ApplicationContext context: Context): TerminalPrefsStore =
        TerminalPrefsStore(
            File(context.filesDir, "ssh_prefs.preferences_pb"),
        )

    @Provides
    @Singleton
    fun provideSshSessionPlatform(@ApplicationContext context: Context): SshSessionPlatform =
        AndroidSshSessionPlatform(context)

    @Provides
    @Singleton
    fun provideSshSyncKeyManager(
        database: SshDatabase,
        keystore: KeystoreAesGcm,
    ): SshSyncKeyManager = SshSyncKeyManager(database, keystore)

    @Provides
    @Singleton
    fun provideSshSyncService(
        database: SshDatabase,
        store: SshStore,
        prefsStore: TerminalPrefsStore,
        subscriptionContract: SubscriptionCredentialContract,
        keyManager: SshSyncKeyManager,
        cipher: SecretCipher,
        keyCipher: KeyMaterialCipher,
        notifier: SshConnectionManager,
    ): SshSyncService = SshSyncService(
        db = database,
        store = store,
        prefsStore = prefsStore,
        subscriptionContract = subscriptionContract,
        keyManager = keyManager,
        cipher = cipher,
        keyCipher = keyCipher,
        notifier = notifier,
    )

    @Provides
    @Singleton
    fun provideWebdavTransport(): WebdavTransport = SocketWebdavTransport()

    @Provides
    @Singleton
    fun provideSshPairingService(
        database: SshDatabase,
        webdav: WebdavSyncService,
        keyManager: SshSyncKeyManager,
        transport: WebdavTransport,
    ): SshPairingService = SshPairingService(
        db = database,
        webdav = webdav,
        keyManager = keyManager,
        transport = transport,
    )

    @Provides
    @Singleton
    fun provideWebdavSyncService(
        database: SshDatabase,
        store: SshStore,
        syncService: SshSyncService,
        keyManager: SshSyncKeyManager,
        cipher: SecretCipher,
        proxy: SshProxyContract,
        dial: SshDialContract,
        transport: WebdavTransport,
    ): WebdavSyncService = WebdavSyncService(
        db = database,
        store = store,
        syncService = syncService,
        keyManager = keyManager,
        cipher = cipher,
        proxy = proxy,
        dial = dial,
        transport = transport,
    )
}
