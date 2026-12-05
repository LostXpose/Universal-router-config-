package com.example.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.example.core.common.DefaultDispatcherProvider
import com.example.core.common.DispatcherProvider
import com.example.core.database.AppDatabase
import com.example.core.database.AppPreferencesRepository
import com.example.core.database.DiagnosticHistoryDao
import com.example.core.database.DiscoveredRouterDao
import com.example.core.network.AndroidNetworkMonitor
import com.example.core.network.DiagnosticsEngine
import com.example.core.network.LocalDiscoveryEngine
import com.example.core.network.NetworkMonitor
import com.example.core.router.api.OkHttpRouterTransport
import com.example.core.router.api.RouterHttpTransport
import com.example.core.router.detection.RouterAdapterRegistry
import com.example.core.security.AndroidKeystoreCryptoManager
import com.example.core.security.CredentialVaultRepository
import com.example.core.security.KeystoreCryptoManager
import com.example.core.security.TlsClientFactory
import com.example.data.repository.DiagnosticsRepository
import com.example.data.repository.NetworkRepository
import com.example.data.repository.RouterManagementRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "universal_master_wifi_prefs")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.appDataStore

    @Provides
    @Singleton
    fun provideKeystoreCryptoManager(): KeystoreCryptoManager = AndroidKeystoreCryptoManager()

    @Provides
    @Singleton
    fun provideAppPreferencesRepository(dataStore: DataStore<Preferences>): AppPreferencesRepository =
        AppPreferencesRepository(dataStore)

    @Provides
    @Singleton
    fun provideCredentialVaultRepository(
        dataStore: DataStore<Preferences>,
        cryptoManager: KeystoreCryptoManager
    ): CredentialVaultRepository = CredentialVaultRepository(dataStore, cryptoManager)

    @Provides
    @Singleton
    fun provideStrictOkHttpClient(): OkHttpClient = TlsClientFactory.createStrictClient()

    @Provides
    @Singleton
    fun provideRouterHttpTransport(client: OkHttpClient): RouterHttpTransport = OkHttpRouterTransport(client)

    @Provides
    @Singleton
    fun provideRouterAdapterRegistry(transport: RouterHttpTransport): RouterAdapterRegistry =
        RouterAdapterRegistry(transport)

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "universal_master_wifi.db")
            .fallbackToDestructiveMigration(true)
            .build()

    @Provides
    fun provideDiagnosticHistoryDao(db: AppDatabase): DiagnosticHistoryDao = db.diagnosticHistoryDao()

    @Provides
    fun provideDiscoveredRouterDao(db: AppDatabase): DiscoveredRouterDao = db.discoveredRouterDao()

    @Provides
    @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context): NetworkMonitor =
        AndroidNetworkMonitor(context)

    @Provides
    @Singleton
    fun provideLocalDiscoveryEngine(
        @ApplicationContext context: Context,
        networkMonitor: NetworkMonitor,
        httpClient: OkHttpClient,
        dispatchers: DispatcherProvider
    ): LocalDiscoveryEngine = LocalDiscoveryEngine(context, networkMonitor, httpClient, dispatchers)

    @Provides
    @Singleton
    fun provideDiagnosticsEngine(
        networkMonitor: NetworkMonitor,
        httpClient: OkHttpClient,
        dispatchers: DispatcherProvider
    ): DiagnosticsEngine = DiagnosticsEngine(networkMonitor, httpClient, dispatchers)

    @Provides
    @Singleton
    fun provideNetworkRepository(
        networkMonitor: NetworkMonitor,
        discoveryEngine: LocalDiscoveryEngine,
        discoveredRouterDao: DiscoveredRouterDao,
        preferencesRepository: AppPreferencesRepository
    ): NetworkRepository = NetworkRepository(networkMonitor, discoveryEngine, discoveredRouterDao, preferencesRepository)

    @Provides
    @Singleton
    fun provideRouterManagementRepository(
        adapterRegistry: RouterAdapterRegistry,
        credentialVault: CredentialVaultRepository,
        preferencesRepository: AppPreferencesRepository
    ): RouterManagementRepository = RouterManagementRepository(adapterRegistry, credentialVault, preferencesRepository)

    @Provides
    @Singleton
    fun provideDiagnosticsRepository(
        diagnosticsEngine: DiagnosticsEngine,
        historyDao: DiagnosticHistoryDao
    ): DiagnosticsRepository = DiagnosticsRepository(diagnosticsEngine, historyDao)
}
